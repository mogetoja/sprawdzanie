package pl.sprawdzanie;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class SprawdzaniePlugin extends JavaPlugin {

    /** Trwajace sprawdzanie. */
    static final class Sprawdzanie {
        final UUID uuid;
        final String nick;
        final String admin;
        int sekundy;

        Sprawdzanie(UUID uuid, String nick, String admin) {
            this.uuid = uuid;
            this.nick = nick;
            this.admin = admin;
        }
    }

    final Map<UUID, Sprawdzanie> sprawdzani = new LinkedHashMap<>();
    /** Czysci gracze, ktorzy byli offline - teleport przy nastepnym wejsciu. */
    final List<String> doTeleportu = new ArrayList<>();

    private File plikDanych;
    private YamlConfiguration dane;
    private Logi logi;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        logi = new Logi(this);
        wczytajDane();

        Komendy komendy = new Komendy(this);
        for (String nazwa : new String[]{"sprawdz", "ustawczasbana", "ustawmiejscesprawdzania", "ustawmiejsceczystego"}) {
            PluginCommand komenda = getCommand(nazwa);
            komenda.setExecutor(komendy);
            komenda.setTabCompleter(komendy);
        }
        Bukkit.getPluginManager().registerEvents(new Zdarzenia(this), this);
        // co sekunde odswiez napis na ekranie sprawdzanych
        Bukkit.getScheduler().runTaskTimer(this, this::odswiez, 20L, 20L);
    }

    // ---------------- werdykty ----------------

    void rozpocznij(Player admin, Player gracz) {
        Location miejsce = miejsce("sprawdzanie");
        if (miejsce == null || miejsce("czysty") == null) {
            blad(admin, "Najpierw ustaw /ustawmiejscesprawdzania i /ustawmiejsceczystego (świat musi być załadowany).");
            return;
        }
        if (!gracz.teleport(miejsce)) {
            blad(admin, "Nie udało się przeteleportować gracza (np. siedzi w pojeździe).");
            return;
        }
        admin.teleport(miejsce);

        Sprawdzanie s = new Sprawdzanie(gracz.getUniqueId(), gracz.getName(), admin.getName());
        sprawdzani.put(s.uuid, s);
        doTeleportu.remove(s.uuid.toString());
        zapiszDane();

        pokazEkran(gracz);
        wiadomoscNaChat(gracz);
        oglos(ChatColor.RED, "sprawdzany", s.nick, s.admin, "", "");
        logi.zapisz(s.admin + " rozpoczął sprawdzanie gracza " + s.nick, Logi.ZOLTY);
    }

    void czysty(Sprawdzanie s, String admin) {
        sprawdzani.remove(s.uuid);
        Player gracz = Bukkit.getPlayer(s.uuid);
        Location miejsce = miejsce("czysty");
        if (gracz != null) {
            gracz.resetTitle();
        }
        if (gracz == null || miejsce == null || !gracz.teleport(miejsce)) {
            doTeleportu.add(s.uuid.toString());
        }
        zapiszDane();
        oglos(ChatColor.GREEN, "czysty", s.nick, admin, "", "");
        logi.zapisz(s.nick + " jest czysty. Sprawdzał: " + s.admin + ", werdykt: " + admin, Logi.ZIELONY);
    }

    /**
     * Banuje komenda z config.yml.
     *
     * @param rodzaj klucz w sekcji "komendy"
     * @return false, gdy komendy nie udalo sie wykonac (sprawdzanie trwa dalej)
     */
    boolean zbanuj(Sprawdzanie s, String admin, String rodzaj, String powod) {
        String czas = czasBana(rodzaj);
        boolean perm = czas.equals("perm");
        String sekcja = (perm ? "komendy." : "komendy-czasowe.") + rodzaj;
        List<String> komendy = getConfig().getStringList(sekcja);
        if (komendy.isEmpty()) {
            getLogger().warning("Brak komend w config.yml: " + sekcja);
            return false;
        }
        // bez {czas} ustawiony czas zostalby po cichu zignorowany
        if (!perm && komendy.stream().noneMatch(k -> k.contains("{czas}"))) {
            getLogger().warning("Brak {czas} w komendzie w config.yml: " + sekcja);
            return false;
        }
        String czasOpis = perm ? "zawsze" : czas;
        // usuwamy PRZED banem, bo ban wyrzuca gracza i wywoluje zdarzenie wyjscia
        sprawdzani.remove(s.uuid);
        boolean udane = true;
        for (String wzor : komendy) {
            String komenda = wzor.replace("{gracz}", s.nick).replace("{admin}", admin)
                    .replace("{czas}", czas);
            if (komenda.startsWith("/")) {
                komenda = komenda.substring(1);
            }
            try {
                udane = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), komenda);
            } catch (RuntimeException e) {
                getLogger().warning("Blad komendy: " + e.getMessage());
                udane = false;
            }
            if (!udane) {
                getLogger().warning("Nie udalo sie wykonac komendy: " + komenda);
                break;
            }
        }
        if (!udane) {
            sprawdzani.put(s.uuid, s);
            logi.zapisz("BŁĄD: ban dla " + s.nick + " nie został wykonany (" + rodzaj + ")", Logi.ZOLTY);
            return false;
        }
        zapiszDane();
        Player gracz = Bukkit.getPlayer(s.uuid);
        if (gracz != null) {
            gracz.resetTitle();
        }
        oglos(ChatColor.RED, "zbanowany", s.nick, admin, powod, czasOpis);
        logi.zapisz(s.nick + " został zbanowany za " + powod + " (czas: " + czasOpis + "). Sprawdzał: " + s.admin
                + ", werdykt: " + admin, Logi.CZERWONY);
        return true;
    }

    void log(String tekst, int kolor) {
        logi.zapisz(tekst, kolor);
    }

    Sprawdzanie znajdz(String nick) {
        for (Sprawdzanie s : sprawdzani.values()) {
            if (s.nick.equalsIgnoreCase(nick)) {
                return s;
            }
        }
        return null;
    }

    // ---------------- czasy banow ----------------

    /** Czas z /ustawczasbana, domyslnie "perm". */
    String czasBana(String rodzaj) {
        String czas = dane.getString("czasy." + rodzaj);
        return czas == null ? "perm" : czas;
    }

    void ustawCzasBana(String rodzaj, String czas) {
        dane.set("czasy." + rodzaj, czas);
        zapiszDane();
    }

    // ---------------- wiadomosci ----------------

    static String kolor(String tekst) {
        return ChatColor.translateAlternateColorCodes('&', tekst);
    }

    void blad(org.bukkit.command.CommandSender kto, String tekst) {
        kto.sendMessage(ChatColor.RED + tekst);
    }

    private void oglos(ChatColor kolor, String klucz, String gracz, String admin, String powod, String czas) {
        String linia = kolor + getConfig().getString("ogloszenia.linia", "================================");
        String tresc = kolor + getConfig().getString("ogloszenia." + klucz, "{gracz}")
                .replace("{gracz}", gracz)
                .replace("{admin}", admin)
                .replace("{powod}", powod)
                .replace("{czas}", czas);
        Bukkit.broadcastMessage(linia);
        Bukkit.broadcastMessage(tresc);
        Bukkit.broadcastMessage(linia);
    }

    void pokazEkran(Player gracz) {
        gracz.sendTitle(kolor(getConfig().getString("ekran.tytul", "")),
                kolor(getConfig().getString("ekran.podtytul", "")), 0, 40, 10);
    }

    void wiadomoscNaChat(Player gracz) {
        for (String linia : getConfig().getStringList("ekran.chat")) {
            gracz.sendMessage(kolor(linia));
        }
    }

    private void odswiez() {
        int co = getConfig().getInt("przypomnienie-co-sekund", 20);
        for (Sprawdzanie s : sprawdzani.values()) {
            Player gracz = Bukkit.getPlayer(s.uuid);
            if (gracz == null) {
                continue;
            }
            pokazEkran(gracz);
            s.sekundy++;
            if (co > 0 && s.sekundy % co == 0) {
                wiadomoscNaChat(gracz);
            }
        }
    }

    // ---------------- miejsca i zapis danych ----------------

    void ustawMiejsce(String nazwa, Location l) {
        String p = "miejsca." + nazwa + ".";
        dane.set(p + "swiat", l.getWorld().getName());
        dane.set(p + "x", l.getX());
        dane.set(p + "y", l.getY());
        dane.set(p + "z", l.getZ());
        dane.set(p + "yaw", (double) l.getYaw());
        dane.set(p + "pitch", (double) l.getPitch());
        zapiszDane();
    }

    Location miejsce(String nazwa) {
        String p = "miejsca." + nazwa + ".";
        String swiat = dane.getString(p + "swiat");
        World w = swiat == null ? null : Bukkit.getWorld(swiat);
        if (w == null) {
            return null;
        }
        return new Location(w, dane.getDouble(p + "x"), dane.getDouble(p + "y"), dane.getDouble(p + "z"),
                (float) dane.getDouble(p + "yaw"), (float) dane.getDouble(p + "pitch"));
    }

    private void wczytajDane() {
        plikDanych = new File(getDataFolder(), "dane.yml");
        dane = YamlConfiguration.loadConfiguration(plikDanych);
        ConfigurationSection sekcja = dane.getConfigurationSection("sprawdzani");
        if (sekcja != null) {
            for (String id : sekcja.getKeys(false)) {
                UUID uuid = UUID.fromString(id);
                sprawdzani.put(uuid, new Sprawdzanie(uuid,
                        sekcja.getString(id + ".nick"), sekcja.getString(id + ".admin")));
            }
        }
        doTeleportu.addAll(dane.getStringList("do-teleportu"));
    }

    void zapiszDane() {
        dane.set("sprawdzani", null);
        for (Sprawdzanie s : sprawdzani.values()) {
            dane.set("sprawdzani." + s.uuid + ".nick", s.nick);
            dane.set("sprawdzani." + s.uuid + ".admin", s.admin);
        }
        dane.set("do-teleportu", new ArrayList<>(doTeleportu));
        try {
            dane.save(plikDanych);
        } catch (IOException e) {
            getLogger().warning("Nie mozna zapisac dane.yml: " + e.getMessage());
        }
    }
}
