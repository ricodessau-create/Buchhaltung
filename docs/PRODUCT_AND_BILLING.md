# Novus Ledger – Produkt- und Abrechnungsmodell

Status: verbindliche Produktvorgabe für die Vorbereitung von Version 1.3.0.

## 1. Geschäftsmodell

- Novus Ledger wird im Google Play Store als kostenpflichtige App mit einmaligem Kaufpreis angeboten.
- Nach dem einmaligen Kauf entstehen für die normale Nutzung keine weiteren Kosten.
- Alle normalen Buchhaltungsfunktionen bleiben ohne Abo und ohne Funktionslimit verfügbar.
- Ausschließlich die optionale Bank-Synchronisierung ist ein kostenpflichtiges Zusatzabonnement.
- Es gibt keine Pflichtregistrierung und keinen kostenpflichtigen Tarif für die Kernbuchhaltung.

## 2. Was dauerhaft im Kaufpreis enthalten ist

Die folgenden Funktionen dürfen nicht hinter ein Abo verschoben werden:

- Rechnungen und Angebote erstellen und verwalten.
- PDF-Rechnungen erstellen, exportieren und teilen.
- Strukturierte E-Rechnungen im korrekt implementierten und validierten Format erstellen und exportieren.
- Kunden, Produkte und Firmendaten verwalten.
- Einnahmen, Ausgaben und manuelle Buchungen erfassen.
- Rechnungen manuell als bezahlt markieren.
- Berichte und steuerliche Auswertungen der vorhandenen App-Funktionen.
- Daten lokal verwalten und exportieren, soweit die jeweilige Funktion angeboten wird.

Insbesondere E-Rechnungen sind Teil der normalen Buchhaltung und keine Premiumfunktion. Eine E-Rechnung darf nur dann als solche angeboten werden, wenn die erzeugte Datei das gewählte strukturierte Format und dessen Pflichtfelder tatsächlich erfüllt und validiert wurde.

## 3. Einzige kostenpflichtige Zusatzfunktion: Bank-Synchronisierung

Das optionale Abo kann folgende Leistungen enthalten:

- Bankkonto über einen lizenzierten Open-Banking-Dienst verbinden.
- Bank anhand der IBAN erkennen und Bank/BIC über ein gepflegtes Verzeichnis auflösen.
- Bank frei suchen und auswählen; die Erkennung bleibt unabhängig vom Anbieter-Verzeichnis.
- Unterstützte Kontoumsätze abrufen.
- Zahlungseingänge mit offenen Rechnungen abgleichen.
- Eindeutige Treffer zur automatischen Zuordnung vorschlagen bzw. nach den dokumentierten Sicherheitsregeln zuordnen.
- Mehrdeutige, unvollständige oder abweichende Zahlungen zur manuellen Prüfung vorlegen.

Die App muss Bankidentifikation, technische Unterstützung durch den Anbieter und tatsächliche Verfügbarkeit getrennt anzeigen. Eine erkannte Bank ist nicht automatisch verbindbar.

## 4. Null-Vorleistungs-Prinzip

Die Bankfunktion darf erst live gehen, wenn ein Anbieter schriftlich bestätigt hat, dass das Modell wirtschaftlich ohne untragbare Vorleistung betrieben werden kann.

Verbindliche Einkaufsbedingungen:
- Keine verpflichtende monatliche Mindestgebühr oder Mindestabnahme, solange keine ausreichenden Abo-Einnahmen vorhanden sind.
- Bevorzugt nutzungsabhängige Abrechnung je aktivem Kunden/Konto oder erfolgreicher Verbindung.
- Keine bezahlte Live-Verbindung vor bestätigtem Kundenabo.
- Klare Regeln für Kündigung, Deaktivierung, Datenlöschung und auslaufende Bankzustimmungen.
- Vertragsprüfung: Weitergabe/Einbindung der Bankdaten-Dienstleistung in ein Endkundenabo muss ausdrücklich zulässig sein.
- Kosten, Steuern, Google-Play-Gebühren, Rückerstattungen und Auszahlungsverzögerungen müssen vor Preisfestlegung einkalkuliert werden.

Keine Produktionsintegration und keine kostenpflichtige Anbieterbestellung, bevor ein konkretes Angebot mit allen Mindestgebühren und Lizenzpflichten vorliegt.

## 5. Google Play Abrechnung

- Der einmalige App-Kauf wird als kostenpflichtige App im Play Console Store Listing konfiguriert; der Preis wird nicht fest im Android-Code hinterlegt.
- Das Bank-Synchronisierungsabo wird – vorbehaltlich der zum Veröffentlichungszeitpunkt geltenden Google-Play-Regeln und etwaiger zulässiger Ausnahmen – über Google Play Billing angeboten.
- Abonnementprodukt, Preis, Laufzeit, Kündigungs- und Verlängerungsbedingungen müssen transparent angezeigt werden.
- Ein Kaufbeleg auf dem Gerät allein darf keinen dauerhaften Zugriff freischalten. Kauf-Token müssen serverseitig gegen Google Play Developer API geprüft werden.
- Der Backend-Entitlement-Status ist maßgeblich. Bei abgelaufenem, widerrufenem oder erstattetem Abo wird die Bank-Synchronisierung gesperrt; lokale Buchhaltungsdaten bleiben zugänglich.
- Keine eigene Kreditkarten- oder Zahlungsdatenabfrage in der App.

## 6. Technische Abhängigkeiten und Freigabesperren

Das Repository enthält derzeit eine Android-App ohne produktiven Novus-Ledger-Backenddienst. Daher darf eine sichtbare Schaltfläche nicht eine bereits funktionierende Bankverbindung oder Abo-Aktivierung vortäuschen.

Vor einer Live-Freigabe erforderlich:
1. Backend für Benutzerkonten, Bankverbindungen, Anbieter-Adapter, verschlüsselte Tokenablage und Kontoumsätze.
2. Serverseitige Google-Play-Kaufprüfung und zuverlässige Entitlement-Verwaltung.
3. Vertrag mit einem Open-Banking-Anbieter, der die Endkunden-/Reseller-Nutzung und das gewünschte Preismodell ausdrücklich gestattet.
4. Preis- und Deckungsbeitragsrechnung, die auch bei geringer Nutzerzahl keine ungedeckten Fixkosten erzeugt.
5. Datenschutz-, Sicherheits- und Aufbewahrungskonzept.
6. Ende-zu-Ende-Tests für Kauf, Erstattung, Kündigung, Aboablauf, Bankverbindung, Kontoumsätze und Datenlöschung.

Bis alle Punkte erfüllt sind, bleibt die Bank-Synchronisierung als „Noch nicht verfügbar“ gekennzeichnet und verursacht keinerlei Kosten.

## 7. Preisgestaltung

Es wird noch kein Abo-Preis im Code festgelegt. Der Preis wird erst nach schriftlichem Anbieterangebot und einer Deckungsbeitragsrechnung festgelegt. Es darf keine kostenlose Testphase aktiviert werden, wenn sie bereits kostenpflichtige Anbieteraufrufe auslösen kann.
