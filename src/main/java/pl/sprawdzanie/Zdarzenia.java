package pl.sprawdzanie;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerQuitEvent;

final class Zdarzenia implements Listener {

    private final SprawdzaniePlugin plugin;
    private final Set<UUID> wyrzuceni = new HashSet<>();

    Zdarzenia(SprawdzaniePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void naChat(AsyncPlayerChatEvent e) {
        if (!czyPrzyznanie(e.getMessage())) {
            return;
        }
        UUID uuid = e.getPlayer().getUniqueId();
        // chat dziala w osobnym watku - wracamy na glowny
        Bukkit.getScheduler().runTask(plugin, () -> {
            SprawdzaniePlugin.Sprawdzanie s = plugin.sprawdzani.get(uuid);
            if (s == null) {
                return;
            }
            plugin.log(s.nick + " przyznał się (sprawdzał: " + s.admin + ")", Logi.CZERWONY);
            if (plugin.getConfig().getBoolean("ban-po-przyznaniu", true)) {
                plugin.zbanuj(s, s.admin, "przyznanie", "cheaty");
            }
        });
    }

    /** Cala wiadomosc musi brzmiec "przyznaje sie" - "nie przyznaje sie" nie liczy sie. */
    static boolean czyPrzyznanie(String wiadomosc) {
        String t = wiadomosc.toLowerCase(Locale.ROOT)
                .replace('ę', 'e')
                .replaceAll("[\"'.!]", "")
                .trim()
                .replaceAll("\\s+", " ");
        return t.equals("przyznaje sie");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void naWyrzucenie(PlayerKickEvent e) {
        wyrzuceni.add(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void naWyjscie(PlayerQuitEvent e) {
        UUID uuid = e.getPlayer().getUniqueId();
        boolean wyrzucony = wyrzuceni.remove(uuid);
        SprawdzaniePlugin.Sprawdzanie s = plugin.sprawdzani.get(uuid);
        if (s == null) {
            return;
        }
        plugin.log(s.nick + (wyrzucony ? " został wyrzucony" : " wyszedł z serwera")
                + " podczas sprawdzania (sprawdzał: " + s.admin + ")", Logi.ZOLTY);
        // za kick nie banujemy automatycznie - to nie decyzja gracza
        if (!wyrzucony && plugin.getConfig().getBoolean("ban-za-wyjscie", false)) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (plugin.sprawdzani.get(uuid) == s) {
                    plugin.zbanuj(s, s.admin, "brakwspolpracy", "brak współpracy");
                }
            });
        }
    }

    @EventHandler
    public void naWejscie(PlayerJoinEvent e) {
        Player gracz = e.getPlayer();
        UUID uuid = gracz.getUniqueId();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!gracz.isOnline()) {
                return;
            }
            if (plugin.sprawdzani.containsKey(uuid)) {
                Location miejsce = plugin.miejsce("sprawdzanie");
                if (miejsce != null) {
                    gracz.teleport(miejsce);
                }
                plugin.pokazEkran(gracz);
                plugin.wiadomoscNaChat(gracz);
                plugin.log(gracz.getName() + " wrócił na serwer w trakcie sprawdzania", Logi.ZOLTY);
            } else if (plugin.doTeleportu.contains(uuid.toString())) {
                Location miejsce = plugin.miejsce("czysty");
                if (miejsce != null && gracz.teleport(miejsce)) {
                    plugin.doTeleportu.remove(uuid.toString());
                    plugin.zapiszDane();
                }
            }
        }, 10L);
    }
}
