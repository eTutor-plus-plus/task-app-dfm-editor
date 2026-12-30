# DFM Editor

Eigenständiger browserbasierter Editor zum Eingeben und Visualisieren von Dimensionalen Faktenmodellen (DFM). Ein Modell enthält höchstens einen `fact`; ein zweiter wird als Fehler an seiner Position gemeldet. Das Projekt ist unabhängig vom `task-administration-ui`.

## Architektur

- `frontend/`: Vue 3, TypeScript, CodeMirror 6 und D3. Der Browser stellt den DFM-Texteditor und die interaktive Graph-Visualisierung bereit.
- `backend/`: Spring Boot auf Java 21. Das Backend verwendet `task-app-dfm-core` zum Parsen und liefert ein neutrales Graph-Modell als JSON an das Frontend.
- `task-app-dfm-core`: Gemeinsame DFM-Fachlogik. Der Editor enthält keinen eigenen Parser.

Im Entwicklungsmodus läuft das Frontend mit Vite auf Port 5173 und leitet `/api` an das Backend auf Port 8082 weiter. Für den Produktions-Build werden die Frontend-Dateien in die Spring-Boot-Anwendung kopiert.

Der Editor unterstützt Zeilenkommentare mit `//` (Syntax-Highlighting, Umschalten mit `Strg+/`; die Formatierung erhält Kommentare) und Beschreibungen an Hierarchie-Verbindungen, z. B. `customer -[customercity]- city` (auch `=[text]=` und `-[text]->`) sowie an Fakt-Dimension-Verbindungen, z. B. `Sales -[soldat]- Time`. Beschreibungen werden als Beschriftung an der Kante dargestellt (bei Fakt-Dimension-Verbindungen an der Kante vom Fakt zum ersten Level der Dimension). Beides wird vom Core-Parser ab Version 1.4.0 unterstützt.

Eingerückte Blöcke (z. B. `fact`, `dimension`, `hierarchy`) lassen sich über die Pfeile neben den Zeilennummern ein- und ausklappen; das Einklappen richtet sich nach der Einrückung, daher zuerst formatieren.

Über das Import-Symbol oberhalb des Editors lässt sich eine lokale Textdatei (`.dfm` oder `.txt`, UTF-8, höchstens 100 KB wie das Request-Limit des Backends) laden. Die Datei wird nur im Browser gelesen und nicht hochgeladen, ersetzt nach Bestätigung den Editorinhalt (mit `Strg+Z` rückgängig zu machen) und wird erst mit **Ausführen** ans Backend gesendet.

Beim Neuladen oder Verlassen der Seite warnt der Browser vor dem Verlust der Eingabe. Bei Bestätigung wird der Editor auf das Beispiel zurückgesetzt. Der Browser bestimmt den Text der Warnung und zeigt sie in der Regel erst nach einer Interaktion mit der Seite an.

Fakt-Dimension-Verbindungen können optional oder mehrfach sein, z. B. `Sales (-) Time;`, `Sales = Time;` oder `Sales (-[soldat]-) Time;`. Mehrere Rollen zur selben Dimension sind möglich (`Invoice -[shipping]- Customer; Invoice -[billing]- Customer;`); unterschiedliche parallele Verbindungen werden getrennt dargestellt. Diese Funktionen benötigen Core ab Version 1.6.0.

Rekursive Hierarchien werden mit `->` geschrieben, mit oder ohne Bezeichnung: `worker -> worker;` bzw. `worker -[supervisor]-> worker;`; die Schleife wird nur bei vorhandener Bezeichnung beschriftet. Auch optionale Verbindungen sind möglich, beispielsweise `worker (->) worker;` oder `worker (-[supervisor]->) worker;`. Eine rekursive Verbindung mit `-` oder `=` (z. B. `worker - worker;`, `worker =[supervisor]= worker;`) ist nicht zulässig; die Fehlermeldung nennt die richtige Schreibweise. Zwischen verschiedenen Levels bleiben mehrfache Verbindungen möglich. Die Pflicht zur Konvergenz und rekursive Verbindungen ohne Bezeichnung benötigen Core ab Version 1.9.0.

Der Core prüft außerdem die Eindeutigkeit von Namen: Die Felder eines Fakts (Measures und Descriptives) dürfen nicht doppelt vorkommen, und Level-Namen sind innerhalb einer Dimension samt der von ihr referenzierten Hierarchien eindeutig. Ein Level wird von genau einem anderen Level erreicht; parallele Verbindungen zwischen denselben zwei Levels (`a -[x]- b; a -[y]- b;`) zählen dabei einmal. Eine Konvergenz (`->`) verbindet genau zwei Levels mit demselben Ziel, und alle Verbindungen dorthin müssen `->` sein, z. B. `Time - day - month -> year; Time - day - week -> year;`. Führen mehr als zwei Levels zu einem Level, wird es als `hierarchy` deklariert und mit `{shared}` referenziert. Rekursive Verbindungen, Fakt-Dimension-Verbindungen und Verbindungen zu `{shared}`/`{cross}` werden nicht mitgezählt. Verstöße meldet der Parser mit Zeile und Spalte. Diese Regeln benötigen Core ab Version 1.10.0.

Fakt- und Dimensionsnamen dürfen auch als Levelnamen vorkommen. Der Dimensionsname muss nicht als Level vorkommen und darf auch später in derselben oder in einer anderen Dimension stehen. Ketten einer Dimension dürfen mit unterschiedlichen Levels beginnen; der Fakt wird jedoch nur mit dem ersten Level der ersten Kette verbunden. Andere Ketten sind nur über gemeinsame Levels damit verbunden. Fakt und gleichnamiges Level sowie gleichnamige Levels verschiedener Dimensionen sind getrennte Knoten. Ein angegebenes Level wird bei der Bewertung berücksichtigt; die Aufgabenbeschreibung sollte die erwarteten Levels festlegen. Diese gelockerten Regeln benötigen den aktuellen lokal installierten Core.

Die Schlüsselwörter `fact`, `dimension` und `hierarchy` sowie die Marker `descriptive`, `shared` und `cross` können nicht der Name eines Fakts, einer Dimension oder einer Hierarchie sein (ohne Beachtung der Groß-/Kleinschreibung). Für Levels, Felder und Beschreibungen bleiben sie erlaubt. Diese Regel benötigt den aktuellen Stand von Core 1.17.0 (neu mit `.\mvnw.cmd clean install` installieren).

Namen und Verbindungsbeschreibungen unterscheiden Groß- und Kleinschreibung: `Time` und `time` sind verschieden und Referenzen müssen exakt übereinstimmen. Schlüsselwörter und Marker müssen kleingeschrieben werden, etwa `fact` und `{shared}`. Gespeicherte Modelle können dadurch ungültig werden oder anders bewertet werden. Dafür wird der aktuelle lokal installierte Stand von Core 1.17.0 benötigt.

Geteilte Hierarchien und Cross-Dimensional Attributes werden einmal mit `hierarchy Name { Kette; ... };` deklariert und mit `{shared} Name` bzw. `{cross} Name` am Ende einer Kette referenziert, z. B. `customer -[customerCity]- {shared} city;` oder `country - {cross} VAT;` (Core-Parser ab Version 1.5.0). Die Deklaration ist verpflichtend. Eine referenzierte Hierarchie muss mindestens zwei eingehende Kanten haben (Core ab Version 1.6.0): Mehrere Referenzen oder mehrere Rollen einer Faktverbindung wie `Invoice -[shipping]- Customer; Invoice -[billing]- Customer;` genügen, eine einzelne Verbindung wird als Fehler gemeldet. Der Einstiegsknoten der Hierarchie wird als Doppelkreis (`{shared}`) bzw. als Kreis mit Bogen (`{cross}`) dargestellt; Syntax-Highlighting und Formatierung kennen die Marker. Eine geteilte Hierarchie kann auch eine explizit angegebene rekursive Verbindung enthalten.

Der äußere Bogen eines Cross-Dimensional Attributes berührt alle eingehenden Kanten, die bis zum inneren Kreis weiterlaufen. Falls ein Halbkreis dafür nicht ausreicht, wird der Bogen verlängert.

Enthält das Modell mehrere Fehler, werden sie alle gemeldet (höchstens 50) und im Editor als Liste mit Zeile und Spalte angezeigt; der Core ab Version 1.12.0 liefert sie gesammelt. Zusätzlich markiert der Editor jeden Fehler an seiner Position: eine rot gewellte Unterstreichung unter dem betroffenen Wort bzw. Zeichen, ein roter Punkt anstelle der Zeilennummer und die Meldung als Tooltip beim Überfahren. Die Markierungen erscheinen nach „Ausführen“ und verschwinden bei der nächsten Änderung des Textes, weil sich die Positionen dann verschieben; anschließend wird die Zeilennummer wieder angezeigt. Fehler ohne Position stehen nur in der Liste. Syntaxfehler werden je Feld, Kette oder Deklaration gemeldet; Prüfungen des Modells (z. B. nicht verbundene Dimensionen oder nicht deklarierte Hierarchien) folgen erst, wenn keine Syntaxfehler mehr vorliegen. Die Antwort der API bei Fehlern lautet `{"errors": [{"message": "…", "line": 1, "column": 12}]}`; `line` und `column` fehlen, wenn keine Position bekannt ist. Die Meldungen erscheinen in der gewählten Sprache (Deutsch oder Englisch; Core ab Version 1.13.0): Das Frontend sendet die Sprache im Header `Accept-Language` mit, das Backend liefert die Texte entsprechend. Ohne Header, bei ungültigem Header oder bei einer anderen Sprache antwortet das Backend auf Englisch. Wird die Sprache umgeschaltet, während Fehler angezeigt werden, fragt der Editor das unveränderte Modell erneut ab, damit die Fehler in der neuen Sprache erscheinen.

Mit Core ab Version 1.16.0 liefert die API zusätzlich zum sprachunabhängigen Fehlercode `code` (Core ab 1.15.0) bei bekannter Position das exklusive Ende `endLine`/`endColumn`. Zeilen und Spalten beginnen bei 1. Der Editor markiert genau diesen Bereich; bei gleichem Anfang und Ende zeigt er die Einfügestelle an, auch am Zeilenende. Bei älteren Antworten ohne Endposition bestimmt er das betroffene Wort oder Zeichen selbst. `sourceFragment` enthält, falls verfügbar, den betroffenen Quelltextausschnitt. Einen optionalen `suggestedCorrection` zeigt der Editor als Korrekturvorschlag in der Liste und im Tooltip an, ohne den Text zu ändern.

## Voraussetzungen

- Java 21
- Node.js 20.19+ oder 22.12+
- npm
- Maven (alternativ der Maven Wrapper im Backend)

## Lokal starten

Solange `task-app-dfm-core` noch nicht in GitHub Packages veröffentlicht ist, muss es zuerst lokal installiert werden. Im Core-Repository ausführen:

```powershell
.\mvnw.cmd clean install
```

Der aktuelle Entwicklungsstand verwendet `task-app-dfm-core:1.18.0`. Diese Version muss lokal installiert oder im Maven-Repository verfügbar sein; das lokale Installieren allein stellt sie dem isolierten Docker-Build nicht zur Verfügung.

Danach das Backend starten:

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

In einem zweiten Terminal das Frontend starten:

```powershell
cd frontend
npm ci
npm run dev
```

Die Oberfläche ist unter <http://localhost:5173> verfügbar. Die Editor-API liegt unter <http://localhost:8082/api/dfm/parse>.

### Browser-Tests

Die Playwright-Tests starten das Frontend automatisch auf Port 4173. Standardmäßig wird die Parse-API mit Fixtures simuliert (`frontend/e2e/fixtures/*.dfm` und `*.json`, die JSON-Dateien stammen aus dem echten Parser); ein laufendes Backend ist dafür nicht erforderlich. Chromium muss einmalig installiert werden:

```powershell
cd frontend
npm ci
npx playwright install chromium
npm run test:e2e
```

Die Tests prüfen für jedes Szenario Graph-Inhalt, Überlappungen von Knoten, Kanten durch fremde Knoten, sich kreuzende Kanten, verdeckte oder sich überlappende Kantenbeschriftungen, Schleifen rekursiver Hierarchien über anderen Knoten, abgeschnittene Knoten und eine lesbare Mindestskalierung. Zusätzlich werden 60 zufällig erzeugte Modelle mit festen Startwerten auf dieselben Layout-Kriterien geprüft (`frontend/e2e/random-layout.spec.ts`).

Weitere Zufallsmodelle lassen sich über einen Bereich von Startwerten prüfen; mit `E2E_LAYOUT_REPORT=1` werden die Befunde je Modell ausgegeben, statt den Test fehlschlagen zu lassen:

```powershell
$env:E2E_LAYOUT_SEEDS = '61-300'
$env:E2E_LAYOUT_REPORT = '1'
npx playwright test e2e/random-layout.spec.ts
```

Mit laufendem Backend (Port 8082) und `E2E_BACKEND=1` wird zusätzlich geprüft, dass der echte Parser noch dieselben Graphen wie die Fixtures liefert:

```powershell
$env:E2E_BACKEND = '1'
npm run test:e2e
```

### Starten in IntelliJ IDEA

Die geteilte Run-Konfiguration **DFM Editor (Dev)** startet Frontend und Backend zusammen. Wähle sie in der Run-Konfigurationsauswahl aus und klicke auf **Run**; zum Beenden genügt **Stop**, wodurch beide Prozesse beendet werden. Die Konfigurationen **DFM Frontend** und **DFM Backend** können auch einzeln gestartet werden.

## Produktions-Build

```powershell
cd frontend
npm ci
npm run build
cd ..\backend
.\mvnw.cmd clean package
```

Das Spring-Boot-JAR enthält danach auch die gebaute Oberfläche. Starten lässt es sich mit:

```powershell
java -jar target\task-app-dfm-editor-0.1.0-SNAPSHOT.jar
```

## Docker

Das mehrstufige Dockerfile baut das Frontend und Backend in separaten Stufen. Das finale Image enthält nur das Spring-Boot-JAR und Java 21; Node.js und Maven bleiben in den Build-Stufen. Für den privaten Bezug von `task-app-dfm-core` wird die lokale Maven-Konfiguration als BuildKit-Secret eingebunden, nicht in das Image kopiert:

```powershell
docker build --secret "id=maven_settings,src=$env:USERPROFILE\.m2\settings.xml" -t dfm-editor:local .
```

Container lokal starten und mit `Ctrl+C` beenden:

```powershell
docker run --rm --name dfm-editor -p 8082:8082 dfm-editor:local
```

Die Anwendung ist anschließend unter <http://localhost:8082> erreichbar. Für einen Server hinter einem Reverse-Proxy kann der Port nur lokal freigegeben werden:

```powershell
docker run -d --name dfm-editor --restart unless-stopped -p 127.0.0.1:8082:8082 dfm-editor:local
docker stop dfm-editor
docker rm dfm-editor
```

Für den Bezug von `task-app-dfm-core` aus GitHub Packages ist ein Maven-Zugang mit Leserechten erforderlich. Das Repository ist im Backend-POM unter der Maven-Server-ID `github-core` eingetragen.

Falls das Core-Artefakt bereits veröffentlicht ist, muss `~/.m2/settings.xml` einen passenden Eintrag enthalten. Verwende dafür einen GitHub-Personal-Access-Token mit `read:packages`; lege den echten Token niemals im Repository ab.

```xml
<settings>
    <servers>
        <server>
            <id>github-core</id>
            <username>YOUR_GITHUB_USERNAME</username>
            <password>YOUR_READ_PACKAGES_TOKEN</password>
        </server>
    </servers>
</settings>
```
