# Sprawdzanie

Plugin Minecraft (Spigot/Paper 1.18+, Java 17+) do sprawdzania graczy.

## Komendy

| Komenda | Opis | Uprawnienie |
|---|---|---|
| `/sprawdz <gracz>` | rozpoczyna sprawdzanie i teleportuje obie osoby | `sprawdzanie.sprawdz` |
| `/sprawdz czysty <gracz>` | gracz jest czysty, teleport na miejsce czystego | `sprawdzanie.sprawdz` |
| `/sprawdz cheaty <gracz>` | ban za cheaty | `sprawdzanie.sprawdz` |
| `/sprawdz brakwspolpracy <gracz>` | ban za brak współpracy | `sprawdzanie.sprawdz` |
| `/ustawczasbana <cheaty\|brakwspolpracy\|przyznanie> <czas\|perm>` | czas bana, np. `30d` | `sprawdzanie.ustaw` |
| `/ustawmiejscesprawdzania` | miejsce sprawdzania | `sprawdzanie.ustaw` |
| `/ustawmiejsceczystego` | miejsce dla czystych graczy | `sprawdzanie.ustaw` |

Uprawnienia domyślnie mają operatorzy.

## Budowanie

```
mvn package
```

Plik `.jar` pojawi się w folderze `target/`.

## Konfiguracja

W `plugins/Sprawdzanie/config.yml` wpisz komendy swojego pluginu od banów
(`komendy` dla banów perm, `komendy-czasowe` z `{czas}` dla czasowych)
oraz opcjonalnie link webhooka Discord.

**Nie wrzucaj linku webhooka do publicznego repozytorium.**

Logi sprawdzania: `plugins/Sprawdzanie/logi.txt`.
