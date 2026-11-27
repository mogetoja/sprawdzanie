package pl.sprawdzanie;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Zapis do pliku logi.txt oraz wysylka na webhook Discord. */
final class Logi {

    static final int CZERWONY = 0xE74C3C;
    static final int ZIELONY = 0x2ECC71;
    static final int ZOLTY = 0xF1C40F;

    private static final DateTimeFormatter CZAS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SprawdzaniePlugin plugin;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    Logi(SprawdzaniePlugin plugin) {
        this.plugin = plugin;
    }

    void zapisz(String tekst, int kolor) {
        String linia = "[" + LocalDateTime.now().format(CZAS) + "] " + tekst + System.lineSeparator();
        try {
            Files.createDirectories(plugin.getDataFolder().toPath());
            Files.write(plugin.getDataFolder().toPath().resolve("logi.txt"),
                    linia.getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            plugin.getLogger().warning("Nie mozna zapisac logu: " + e.getMessage());
        }
        webhook(tekst, kolor);
    }

    private void webhook(String tekst, int kolor) {
        String url = plugin.getConfig().getString("webhook-url", "").trim();
        if (url.isEmpty()) {
            return;
        }
        // "_" w nickach jest escapowane, zeby Discord nie robil z tego kursywy
        String opis = tekst.replace("_", "\\_");
        String json = "{\"allowed_mentions\":{\"parse\":[]},\"embeds\":[{"
                + "\"title\":\"Sprawdzanie\","
                + "\"description\":\"" + json(opis) + "\","
                + "\"color\":" + kolor + "}]}";
        try {
            HttpRequest zapytanie = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                    .build();
            // asynchronicznie - nie zatrzymuje serwera
            http.sendAsync(zapytanie, HttpResponse.BodyHandlers.discarding())
                    .whenComplete((odp, blad) -> {
                        if (blad != null) {
                            plugin.getLogger().warning("Webhook nie dziala: " + blad.getClass().getSimpleName());
                        } else if (odp.statusCode() >= 300) {
                            plugin.getLogger().warning("Webhook zwrocil kod " + odp.statusCode());
                        }
                    });
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("Zly link webhooka w config.yml");
        }
    }

    static String json(String s) {
        StringBuilder out = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') {
                out.append('\\').append(c);
            } else if (c < 32) {
                out.append(String.format("\\u%04x", (int) c));
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }
}
