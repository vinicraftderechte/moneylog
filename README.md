# HugoSMP MoneyLog

Client-Mod (Fabric) für Minecraft 26.2, 26.3 und 26.4. **Entwicklungsfassung 0.2.0.**

> **Warnung:** HugoSMP erlaubt nur die Mods aus seiner Liste und verbietet Makros (außer Verkaufen und Spawner).
> Diese Mod steht nicht auf der Liste und schickt Befehle automatisch. Ein Bann ist möglich.

## Benutzen
- `/moneylog Spielername` ruft `/money log 1 Spielername`, `2`, `3` ... ab und rechnet zusammen.
- `/moneylog stop` bricht ab.

## Installieren
1. Auf GitHub: **Actions** → letzter grüner Lauf → unten **HugoSMP-MoneyLog-<deine Version>** herunterladen und entpacken.
2. Die `.jar` ohne `sources` im Namen in den `mods`-Ordner legen (oder im NoRisk Client beim Profil hinzufügen).
3. Fabric Loader und Fabric API müssen installiert sein.

## Stand
- Seiten- und Rechenlogik: automatische Tests (mit erfundenen Zeilen).
- **Nicht bestätigt:** das echte Chatformat von HugoSMP, Seitenanzeige, Farben, NoRisk Client.
- Nicht eindeutige Zeilen werden nicht mitgerechnet. Alle Zeilen stehen in `moneylog-debug.txt` im Minecraft-Ordner.
- Seitenanzeige erkannt werden: `Seite 1/4`, `Seite 1 von 4`, `(1/4)`. Sonst wird weitergeblättert, bis nichts Neues kommt, und das Ergebnis als unvollständig markiert.
- Gleiche Zeilen auf verschiedenen Seiten werden gezählt und gemeldet (zwei gleiche Zahlungen sind möglich).
