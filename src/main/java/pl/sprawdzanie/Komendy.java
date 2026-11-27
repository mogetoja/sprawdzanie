package pl.sprawdzanie;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

final class Komendy implements CommandExecutor, TabCompleter {

    private static final List<String> WERDYKTY = Arrays.asList("cheaty", "czysty", "brakwspolpracy");

    private static final List<String> RODZAJE = Arrays.asList("cheaty", "brakwspolpracy", "przyznanie");
    private static final List<String> CZASY = Arrays.asList("1d", "3d", "7d", "14d", "30d", "perm");

    private final SprawdzaniePlugin plugin;

    Komendy(SprawdzaniePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender kto, Command komenda, String alias, String[] args) {
        String nazwa = komenda.getName().toLowerCase(Locale.ROOT);
        if (nazwa.equals("ustawczasbana")) {
            return czasBana(kto, args);
        }
        if (!nazwa.equals("sprawdz")) {
            ustaw(kto, nazwa.equals("ustawmiejsceczystego") ? "czysty" : "sprawdzanie");
            return true;
        }
        // sprawdzany nie moze sam sobie dac werdyktu
        if (kto instanceof Player && plugin.sprawdzani.containsKey(((Player) kto).getUniqueId())) {
            plugin.blad(kto, "Nie możesz tego użyć, gdy jesteś sprawdzany.");
            return true;
        }
        if (args.length == 0 || args.length > 2) {
            return false;
        }
        // dziala "/sprawdz czysty Nick" oraz "/sprawdz Nick czysty"
        String pierwszy = args[0].toLowerCase(Locale.ROOT);
        if (WERDYKTY.contains(pierwszy)) {
            werdykt(kto, pierwszy, args.length == 2 ? args[1] : null);
        } else if (args.length == 2) {
            String drugi = args[1].toLowerCase(Locale.ROOT);
            if (!WERDYKTY.contains(drugi)) {
                return false;
            }
            werdykt(kto, drugi, args[0]);
        } else {
            start(kto, args[0]);
        }
        return true;
    }

    private boolean czasBana(CommandSender kto, String[] args) {
        if (args.length == 0) {
            for (String rodzaj : RODZAJE) {
                kto.sendMessage(ChatColor.GREEN + rodzaj + ": " + plugin.czasBana(rodzaj));
            }
            kto.sendMessage(ChatColor.GREEN + "Zmiana: /ustawczasbana <rodzaj> <czas|perm>");
            return true;
        }
        String rodzaj = args[0].toLowerCase(Locale.ROOT);
        if (args.length > 2 || !RODZAJE.contains(rodzaj)) {
            return false;
        }
        if (args.length == 1) {
            kto.sendMessage(ChatColor.GREEN + "Czas bana za " + rodzaj + ": " + plugin.czasBana(rodzaj));
            return true;
        }
        String czas = args[1].toLowerCase(Locale.ROOT);
        // liczba + jednostka: s, m (minuty), h, d, w, mo (miesiace), y
        if (!czas.equals("perm") && !czas.matches("[1-9][0-9]{0,5}(s|m|h|d|w|mo|y)")) {
            plugin.blad(kto, "Zły czas. Przykłady: 30m, 12h, 7d, 2w, 1mo, 1y, perm");
            return true;
        }
        plugin.ustawCzasBana(rodzaj, czas);
        kto.sendMessage(ChatColor.GREEN + "Ustawiono czas bana za " + rodzaj + ": " + czas);
        plugin.log(kto.getName() + " ustawił czas bana za " + rodzaj + ": " + czas, Logi.ZOLTY);
        return true;
    }

    private void ustaw(CommandSender kto, String miejsce) {
        if (!(kto instanceof Player)) {
            plugin.blad(kto, "Tej komendy można użyć tylko w grze.");
            return;
        }
        plugin.ustawMiejsce(miejsce, ((Player) kto).getLocation());
        kto.sendMessage(ChatColor.GREEN + (miejsce.equals("czysty")
                ? "Ustawiono miejsce czystego." : "Ustawiono miejsce sprawdzania."));
    }

    private void start(CommandSender kto, String nick) {
        if (!(kto instanceof Player)) {
            plugin.blad(kto, "Sprawdzanie można rozpocząć tylko w grze.");
            return;
        }
        Player gracz = Bukkit.getPlayerExact(nick);
        if (gracz == null) {
            plugin.blad(kto, "Gracz " + nick + " nie jest online.");
        } else if (gracz.getUniqueId().equals(((Player) kto).getUniqueId())) {
            plugin.blad(kto, "Nie możesz sprawdzić samego siebie.");
        } else if (plugin.sprawdzani.containsKey(gracz.getUniqueId())) {
            plugin.blad(kto, "Ten gracz jest już sprawdzany.");
        } else {
            plugin.rozpocznij((Player) kto, gracz);
        }
    }

    private void werdykt(CommandSender kto, String werdykt, String nick) {
        SprawdzaniePlugin.Sprawdzanie s = null;
        if (nick != null) {
            s = plugin.znajdz(nick);
        } else if (plugin.sprawdzani.size() == 1) {
            s = plugin.sprawdzani.values().iterator().next();
        }
        if (s == null) {
            plugin.blad(kto, nick == null
                    ? "Podaj nick: /sprawdz " + werdykt + " <gracz>"
                    : "Gracz " + nick + " nie jest sprawdzany.");
            return;
        }
        if (werdykt.equals("czysty")) {
            plugin.czysty(s, kto.getName());
            return;
        }
        String powod = werdykt.equals("cheaty") ? "cheaty" : "brak współpracy";
        if (!plugin.zbanuj(s, kto.getName(), werdykt, powod)) {
            plugin.blad(kto, "Nie udało się wykonać komendy bana - popraw config.yml (szczegóły w konsoli).");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender kto, Command komenda, String alias, String[] args) {
        List<String> podpowiedzi = new ArrayList<>();
        boolean czas = komenda.getName().equalsIgnoreCase("ustawczasbana");
        if (!czas && !komenda.getName().equalsIgnoreCase("sprawdz")) {
            return podpowiedzi;
        }
        if (czas) {
            if (args.length == 1) {
                podpowiedzi.addAll(RODZAJE);
            } else if (args.length == 2) {
                podpowiedzi.addAll(CZASY);
            }
        } else if (args.length == 1) {
            podpowiedzi.addAll(WERDYKTY);
            for (Player p : Bukkit.getOnlinePlayers()) {
                // nie zdradzamy adminow na vanishu
                if (!(kto instanceof Player) || ((Player) kto).canSee(p)) {
                    podpowiedzi.add(p.getName());
                }
            }
        } else if (args.length == 2) {
            if (WERDYKTY.contains(args[0].toLowerCase(Locale.ROOT))) {
                for (SprawdzaniePlugin.Sprawdzanie s : plugin.sprawdzani.values()) {
                    podpowiedzi.add(s.nick);
                }
            } else {
                podpowiedzi.addAll(WERDYKTY);
            }
        }
        if (args.length > 0) {
            String wpisane = args[args.length - 1].toLowerCase(Locale.ROOT);
            podpowiedzi.removeIf(p -> !p.toLowerCase(Locale.ROOT).startsWith(wpisane));
        }
        return podpowiedzi;
    }
}
