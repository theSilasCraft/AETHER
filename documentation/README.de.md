# AETHER CLIENT – Deutsche Übersicht

AETHER ist ein eigenständiger Minecraft-Java-Launcher mit Client-Vorschau, Modul- und
HUD-System, Liquid-Glass-Oberfläche, Modrinth-/CurseForge-Verwaltung und vollständiger
deutscher sowie englischer Benutzeroberfläche. Minecraft Bedrock Edition wird nicht
unterstützt.

Die englischen Seiten in diesem Ordner sind die vollständige Referenz. Diese Seite fasst
Aufbau, Benutzung und die ehrlichen Grenzen des Builds auf Deutsch zusammen.

## Was in diesem Build enthalten und geprüft ist

- **Launcher:** Home, Spielen, Versionen, Mods, Modpacks, Freunde, Kosmetik, Profile,
  Downloads, Einstellungen und Konto.
- **Mehrere Installationen:** Jede Installation besitzt ihr eigenes Spielverzeichnis,
  eigene Mods, Konfiguration, Spielstände und Modul-/HUD-Einstellungen. Versionen,
  Bibliotheken und Assets werden gemeinsam genutzt.
- **Installationen:** Vanilla über die offiziellen Mojang-Metadaten mit Prüfsummen,
  Fabric und Quilt über ihre offiziellen Meta-APIs, Forge und NeoForge über ihre
  offiziellen Installer.
- **Module:** 47 Module in den Kategorien HUD, Visual, Utility, Performance und
  Interface. Jedes Modul hat ID, Name, Beschreibung, Kategorie, Einstellungen,
  Standardwerte, Persistenz, Zurücksetzen und Kompatibilitätsangaben.
- **Modulverwaltung:** Die Client-Seite zeigt alle Module, Suche, Ein-/Ausschalten,
  Einstellungen und Tastenkombinationen. Die 15 reinen In-Game-Module sind als
  **In diesem Build nicht verfügbar** gekennzeichnet; ihre Bedienelemente sind deaktiviert.
- **HUD-Editor:** Ziehen und Ablegen, Raster, Einrasten, Hilfslinien, Deckkraft, Skalierung,
  Sperren, Voreinstellungen, Rückgängig/Wiederholen und Persistenz.
- **Wegpunkte:** Eigene Orte erstellen, bearbeiten, umbenennen, löschen, mit Symbol,
  Farbe, Notiz und Dimension versehen sowie als JSON importieren und exportieren. Die
  Verwaltung ist im Client unter Utility → Wegpunkte → „Wegpunkte verwalten“ erreichbar.
- **Mods und Modpacks:** Einheitliche Suche bei Modrinth und CurseForge,
  Abhängigkeitsprüfung, Konfliktprüfung, Installation, Aktualisierung, Entfernen und
  isolierte Modpack-Installationen.
- **Konto:** Microsoft-Gerätecode-Anmeldung, verschlüsselter Tokenspeicher, mehrere Konten.
- **Sprache:** Englisch und Deutsch mit sofortigem Wechsel, gespeicherter Auswahl und
  englischem Rückfall. Alle sichtbaren Texte, Module, Einstellungen und Hinweise sind
  übersetzt; Umlaute und lange deutsche Texte werden unterstützt.
- **Sicherheit:** HTTPS für alle entfernten Verbindungen, Prüfsummen für Downloads,
  verschlüsselte Geheimnisse, Eingabeprüfung und atomare Konfigurationsdateien.

## Was ausdrücklich nicht enthalten ist oder eingeschränkt gilt

- **In-Game-Brücke nur für Fabric 1.21.1.** Eine echte, rein clientseitige Fabric-Brücke
  liegt in `bridge/fabric-1.21.1` und wurde auf diesem Rechner end-to-end verifiziert
  (Installation, Start, Weltbeitritt, 13 HUD-Renderer aufgerufen, davon 11 sichtbar gezeichnet –
  Rüstung und Tränke haben im leeren Verifikationsinventar nichts zu zeichnen). Für Forge, NeoForge, Quilt
  und andere Minecraft-Versionen gibt es keine Brücke; diese bleiben **UNVERIFIED**.
- **Kein gehosteter Freunde-Dienst.** Der lokale Freunde-Speicher und der optionale
  HTTP-Vertrag sind implementiert; den Server muss der Betreiber bereitstellen. Siehe
  [backend.md](backend.md).
- **Kein signiertes Installationspaket.** Die macOS-`.dmg`, der Windows-`.exe`-Installer und
  die Linux-`.tar.gz` sind unsigniert. Windows- und Linux-Paket wurden auf macOS gebaut und nur
  strukturell geprüft; sie wurden weder unter Windows installiert oder gestartet noch unter Linux
  gestartet.
- **Keine Live-Prüfung jeder Minecraft-/Loader-Kombination.** Die Kompatibilitätsmatrix
  unterscheidet „implementiert“ von „verifiziert“.
- **Keine Übersetzung fremder Mod-Beschreibungen.** Drittanbietertexte bleiben in ihrer
  Originalsprache, sofern keine offizielle Übersetzung vorliegt.

## Architektur

```
core/                  Pfade, JSON, Protokollierung, Module, Einstellungen, Installationen
localization/          Übersetzungskatalog und EN/DE-Ressourcen
rendering/             Java2D-Zeichnung, Schriften, Farben, Symbole, Animation
liquid-glass/          Glaswerkstoffe und Renderer
ui/                    Widgets, Dialoge, Hinweise, Bildschirmrahmen
launcher/              Swing-Anwendung, alle Seiten, Startvorgang, Vorschau
modules/               die 47 Modulimplementierungen
hud/                   HUD-Layout, Einrasten, Voreinstellungen, Wegpunkte
settings/              Anwendungs-Einstellungen
mod-manager/           einheitlicher Mod-Katalog
modrinth-integration/  offizieller Modrinth-Client
curseforge-integration/ offizieller CurseForge-Client
modpack-manager/       isolierte Modpack-Verwaltung
download-engine/       parallele Download-Warteschlange mit Prüfsummen
dependency-resolver/   Abhängigkeitsgraph und Zyklenerkennung
authentication/        Microsoft-OAuth und Tokenspeicher
networking/            gemeinsamer HTTP-Client und Fehleraufbereitung
compatibility/         Versions-/Loader-Matrix
version-adapters/      Java-Erkennung und versionsunabhängige Hilfen
friends/, social/      lokale Freunde und optionaler sozialer Dienst
cosmetics/             rein kosmetische Anpassung
tests/                 JUnit-5-Testreihe
documentation/         Architektur, Kompatibilität, Build, Sicherheit, Grenzen
packaging/             reproduzierbare macOS-/Windows-/Linux-Paketierung
```

Versionen und Loader sind über Schnittstellen und Adapter getrennt. Der Launcher hängt
nicht von der Minecraft-Laufzeit ab; neue Versionen werden über Adapter ergänzt, nicht
durch Umschreiben des gesamten Clients.

## Bauen, Starten und Testen

Voraussetzungen: macOS 12+ auf Apple Silicon (die `.dmg` ist arm64), 64-Bit-Windows 10/11
(die `.exe` ist x64) oder ein aktueller Linux-Desktop; Java 21 zum Bauen. Minecraft selbst
lädt der Launcher herunter.

```bash
./gradlew :launcher:run      # Launcher starten
./gradlew :tests:test        # automatisierte Tests
```

Datenverzeichnis:

- macOS: `~/Library/Application Support/AETHER`
- Windows: `%APPDATA%\AETHER`
- Linux: `~/.aether` oder `$XDG_DATA_HOME/aether`

Mit `-Daether.home=/pfad` oder `AETHER_HOME=/pfad` lässt sich ein anderes Verzeichnis
wählen. Die macOS-Paketierung erfolgt mit `./packaging/build-macos.sh`. Der
Windows-Installer wird mit `./packaging/build-windows-exe.sh` auch von macOS aus erzeugt
(`dist/AETHER-1.0.0-windows.exe`, unsigniert, mit privatem Java 21 x64). Unter Windows steht
zusätzlich `packaging/build-windows.ps1` für ein portables App-Image bereit. Die Linux-Datei
entsteht mit `./packaging/build-linux.sh` ebenfalls auf macOS:
`dist/AETHER-1.0.0-linux-x64.tar.gz` ist ein portables, selbstenthaltenes x64-Archiv mit
privatem Java 21 und `install.sh` für eine Installation ohne Root. Unter [`dist/`](../dist/)
liegen
alle drei fertigen Dateien.

## Sprache

Der Wechsel unter **Einstellungen → Allgemein → Sprache** wirkt sofort und bleibt nach
einem Neustart erhalten. Neue Texte werden über Übersetzungsschlüssel ergänzt; sichtbare
Texte werden nicht hartkodiert. Siehe [localization.md](localization.md).

## Weitere Dokumentation

- [Architektur](architecture.md)
- [Kompatibilitätsmatrix](compatibility-matrix.md)
- [Bauen und Veröffentlichen](build-and-release.md)
- [Tests](testing.md)
- [Sicherheit und Datenschutz](security.md)
- [Lokalisierung](localization.md)
- [Bekannte Grenzen und Fahrplan](limitations.md)
- [Freunde-Backend-Vertrag](backend.md)

Minecraft ist eine Marke von Mojang Studios. AETHER steht in keiner Verbindung zu Mojang
oder Microsoft. Modrinth- und CurseForge-Inhalte unterliegen den jeweiligen Lizenzen und
Nutzungsbedingungen; AETHER verteilt keine Mod-Dateien, sondern lädt sie von den
offiziellen Plattformen.
