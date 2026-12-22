-- DPA partner (Allegato 3): BOZZE. Solo DB vuoto / prima installazione.
-- File UTF-8 con newline veri. Eseguire da file, mai incollare in psql:
--   \i /path/03_insert_dpa_draft.sql
-- Hash calcolato nel database. Skip se la riga esiste già.
BEGIN;
SET LOCAL ROLE partner_app;

INSERT INTO contract_templates (type, version, locale, title, body_markdown, body_sha256, published_at)
SELECT 'DPA', 1, 'de-AT', 'Auftragsverarbeitungsvertrag (AVV / DPA) — Anlage 3', v.body,
       encode(sha256(convert_to(v.body, 'UTF8')), 'hex'), NULL
FROM (SELECT $boddeat$# Auftragsverarbeitungsvertrag (AVV / DPA) — Anlage 3
**gemäß Art. 28 der Verordnung (EU) 2016/679 (DSGVO)**

## Parteien

**Verantwortlicher:** der Endkunde, der den Telemaco-Dienst über den Partner aktiviert.

**Auftragsverarbeiter:** {{reseller_legal_name}}, mit Sitz in {{reseller_address}}, USt-IdNr. {{reseller_vat}} — nachfolgend „Partner“.

**Unterauftragsverarbeiter:** [Telemaco / ChatChat — Vertragsentität zu bestätigen], [Anschrift] — der die technische Infrastruktur bereitstellt.

## Gegenstand und Dauer

Der Partner verarbeitet personenbezogene Daten der Endnutzer des Kunden ausschließlich, um die vom Hauptvertrag erfassten Dialog-Assistenzdienste zu erbringen. Die Verarbeitung dauert so lange wie der Vertrag und endet mit dessen Ablauf oder Beendigung.

## Kategorien verarbeiteter Daten

- Identifikationsdaten des Endnutzers (Name, Vorname, E-Mail-Adresse, Telefonnummer), soweit im Gespräch angegeben.
- Inhalt der Assistenzgespräche.
- Technische Sitzungsmetadaten (Zeitstempel, anonyme Sitzungskennungen).

Besondere Kategorien (Art. 9 DSGVO), einschließlich Gesundheitsdaten, können anfallen, wenn der Endkunde im medizinischen Bereich tätig ist. Die automatische Schwärzung erfasst nur E-Mail-Adressen und Telefonnummern; Namen, Symptome und andere im Chat eingegebene Texte können das Sprachmodell (DeepInfra, primär, und Together.ai, Reserve, USA) unter Standardvertragsklauseln erreichen. Partner und Endkunde müssen dies in der Information der betroffenen Personen und, soweit erforderlich, in einer Datenschutz-Folgenabschätzung angeben.

## Weisungen des Verantwortlichen

Der Partner verarbeitet die Daten ausschließlich nach den dokumentierten Weisungen des Verantwortlichen und nutzt sie nicht für eigene Zwecke. Jede weitere Verarbeitung bedarf einer schriftlichen Weisung des Verantwortlichen.

## Sicherheitsmaßnahmen (Art. 32 DSGVO)

Der Partner trifft geeignete technische und organisatorische Maßnahmen, darunter:

- Verschlüsselung bei der Übertragung (TLS 1.2+) und im Ruhezustand (AES-256).
- Zugriff auf die Daten nur für befugtes Personal nach dem Need-to-know-Prinzip.
- Gesprächsprotokolle werden gemäß der branchenbezogenen Frist des Endkunden aufbewahrt (medizinisch: 24 Monate ab dem Gespräch; Hotel, Restaurant, B&B und Beauty: 12 Monate ab Termin oder Gespräch; allgemeine Assistenz: 6 Monate ab dem Gespräch) und anschließend gelöscht, sofern keine gesetzliche Pflicht entgegensteht.
- Meldung von Datenschutzverletzungen an den Verantwortlichen innerhalb von 48 Stunden nach Kenntnis.

## Unterauftragsverarbeiter

Der Partner ist berechtigt, den oben genannten Unterauftragsverarbeiter für die technische Infrastruktur einzusetzen. Änderungen werden dem Verantwortlichen mit 30 Tagen Vorlauf mitgeteilt; der Verantwortliche kann innerhalb dieser Frist schriftlich widersprechen.

## Rechte der betroffenen Personen

Der Partner unterstützt den Verantwortlichen bei der Bearbeitung von Anfragen betroffener Personen (Auskunft, Berichtigung, Löschung, Übertragbarkeit, Widerspruch) innerhalb der DSGVO-Fristen und in jedem Fall binnen 5 Werktagen nach Eingang.

## Rückgabe und Löschung der Daten

Nach Vertragsende gibt der Partner nach Wahl des Verantwortlichen alle in dessen Auftrag verarbeiteten personenbezogenen Daten zurück oder löscht sie sicher und bestätigt die Löschung binnen 30 Tagen schriftlich.

## Audit

Der Verantwortliche ist berechtigt, die Einhaltung dieses Vertrags zu überprüfen, auch durch unabhängige Audits, mit mindestens 15 Werktagen schriftlicher Vorankündigung. Die Auditkosten trägt der Verantwortliche.

## Übermittlung außerhalb der EU

Der Partner übermittelt personenbezogene Daten nicht außerhalb des Europäischen Wirtschaftsraums ohne vorherige schriftliche Zustimmung des Verantwortlichen und ohne geeignete Garantien nach Art. 46 bis 49 DSGVO. Die schriftliche Zustimmung gilt hiermit für DeepInfra, Inc. und Together Computer, Inc. (Together.ai) auf Grundlage der Standardvertragsklauseln (SCC).

## Haftung

Die Parteien haften gegenüber betroffenen Personen und Aufsichtsbehörden nach Art. 82 und 83 DSGVO entsprechend ihren jeweiligen Rollen.

## Gerichtsstand

Für alle Streitigkeiten aus diesem Vertrag sind die Gerichte in [●] zuständig, unbeschadet zwingender Vorschriften und der unionsrechtlichen Zuständigkeitsregeln.

---
*Version 1.0 — [Datum]*
$boddeat$::text AS body) v
WHERE NOT EXISTS (
  SELECT 1 FROM contract_templates WHERE type = 'DPA' AND version = 1 AND locale = 'de-AT'
);

INSERT INTO contract_templates (type, version, locale, title, body_markdown, body_sha256, published_at)
SELECT 'DPA', 1, 'de-DE', 'Auftragsverarbeitungsvertrag (AVV / DPA) — Anlage 3', v.body,
       encode(sha256(convert_to(v.body, 'UTF8')), 'hex'), NULL
FROM (SELECT $boddede$# Auftragsverarbeitungsvertrag (AVV / DPA) — Anlage 3
**gemäß Art. 28 der Verordnung (EU) 2016/679 (DSGVO)**

## Parteien

**Verantwortlicher:** der Endkunde, der den Telemaco-Dienst über den Partner aktiviert.

**Auftragsverarbeiter:** {{reseller_legal_name}}, mit Sitz in {{reseller_address}}, USt-IdNr. {{reseller_vat}} — nachfolgend „Partner“.

**Unterauftragsverarbeiter:** [Telemaco / ChatChat — Vertragsentität zu bestätigen], [Anschrift] — der die technische Infrastruktur bereitstellt.

## Gegenstand und Dauer

Der Partner verarbeitet personenbezogene Daten der Endnutzer des Kunden ausschließlich, um die vom Hauptvertrag erfassten Dialog-Assistenzdienste zu erbringen. Die Verarbeitung dauert so lange wie der Vertrag und endet mit dessen Ablauf oder Beendigung.

## Kategorien verarbeiteter Daten

- Identifikationsdaten des Endnutzers (Name, Vorname, E-Mail-Adresse, Telefonnummer), soweit im Gespräch angegeben.
- Inhalt der Assistenzgespräche.
- Technische Sitzungsmetadaten (Zeitstempel, anonyme Sitzungskennungen).

Besondere Kategorien (Art. 9 DSGVO), einschließlich Gesundheitsdaten, können anfallen, wenn der Endkunde im medizinischen Bereich tätig ist. Die automatische Schwärzung erfasst nur E-Mail-Adressen und Telefonnummern; Namen, Symptome und andere im Chat eingegebene Texte können das Sprachmodell (DeepInfra, primär, und Together.ai, Reserve, USA) unter Standardvertragsklauseln erreichen. Partner und Endkunde müssen dies in der Information der betroffenen Personen und, soweit erforderlich, in einer Datenschutz-Folgenabschätzung angeben.

## Weisungen des Verantwortlichen

Der Partner verarbeitet die Daten ausschließlich nach den dokumentierten Weisungen des Verantwortlichen und nutzt sie nicht für eigene Zwecke. Jede weitere Verarbeitung bedarf einer schriftlichen Weisung des Verantwortlichen.

## Sicherheitsmaßnahmen (Art. 32 DSGVO)

Der Partner trifft geeignete technische und organisatorische Maßnahmen, darunter:

- Verschlüsselung bei der Übertragung (TLS 1.2+) und im Ruhezustand (AES-256).
- Zugriff auf die Daten nur für befugtes Personal nach dem Need-to-know-Prinzip.
- Gesprächsprotokolle werden gemäß der branchenbezogenen Frist des Endkunden aufbewahrt (medizinisch: 24 Monate ab dem Gespräch; Hotel, Restaurant, B&B und Beauty: 12 Monate ab Termin oder Gespräch; allgemeine Assistenz: 6 Monate ab dem Gespräch) und anschließend gelöscht, sofern keine gesetzliche Pflicht entgegensteht.
- Meldung von Datenschutzverletzungen an den Verantwortlichen innerhalb von 48 Stunden nach Kenntnis.

## Unterauftragsverarbeiter

Der Partner ist berechtigt, den oben genannten Unterauftragsverarbeiter für die technische Infrastruktur einzusetzen. Änderungen werden dem Verantwortlichen mit 30 Tagen Vorlauf mitgeteilt; der Verantwortliche kann innerhalb dieser Frist schriftlich widersprechen.

## Rechte der betroffenen Personen

Der Partner unterstützt den Verantwortlichen bei der Bearbeitung von Anfragen betroffener Personen (Auskunft, Berichtigung, Löschung, Übertragbarkeit, Widerspruch) innerhalb der DSGVO-Fristen und in jedem Fall binnen 5 Werktagen nach Eingang.

## Rückgabe und Löschung der Daten

Nach Vertragsende gibt der Partner nach Wahl des Verantwortlichen alle in dessen Auftrag verarbeiteten personenbezogenen Daten zurück oder löscht sie sicher und bestätigt die Löschung binnen 30 Tagen schriftlich.

## Audit

Der Verantwortliche ist berechtigt, die Einhaltung dieses Vertrags zu überprüfen, auch durch unabhängige Audits, mit mindestens 15 Werktagen schriftlicher Vorankündigung. Die Auditkosten trägt der Verantwortliche.

## Übermittlung außerhalb der EU

Der Partner übermittelt personenbezogene Daten nicht außerhalb des Europäischen Wirtschaftsraums ohne vorherige schriftliche Zustimmung des Verantwortlichen und ohne geeignete Garantien nach Art. 46 bis 49 DSGVO. Die schriftliche Zustimmung gilt hiermit für DeepInfra, Inc. und Together Computer, Inc. (Together.ai) auf Grundlage der Standardvertragsklauseln (SCC).

## Haftung

Die Parteien haften gegenüber betroffenen Personen und Aufsichtsbehörden nach Art. 82 und 83 DSGVO entsprechend ihren jeweiligen Rollen.

## Gerichtsstand

Für alle Streitigkeiten aus diesem Vertrag sind die Gerichte in [●] zuständig, unbeschadet zwingender Vorschriften und der unionsrechtlichen Zuständigkeitsregeln.

---
*Version 1.0 — [Datum]*
$boddede$::text AS body) v
WHERE NOT EXISTS (
  SELECT 1 FROM contract_templates WHERE type = 'DPA' AND version = 1 AND locale = 'de-DE'
);

INSERT INTO contract_templates (type, version, locale, title, body_markdown, body_sha256, published_at)
SELECT 'DPA', 1, 'en-IE', 'Data Processing Agreement (DPA) — Annex 3', v.body,
       encode(sha256(convert_to(v.body, 'UTF8')), 'hex'), NULL
FROM (SELECT $bodenie$# Data Processing Agreement (DPA) — Annex 3
**pursuant to Art. 28 of Regulation (EU) 2016/679 (GDPR)**

## Parties

**Controller:** the end-customer who activates the Telemaco service through the Partner.

**Processor:** {{reseller_legal_name}}, registered at {{reseller_address}}, VAT {{reseller_vat}} — hereinafter "Partner".

**Sub-processor:** [Telemaco / ChatChat — contracting entity to be confirmed], [registered address] — providing the technical infrastructure.

## Subject matter and duration

The Partner processes personal data of the Controller's end-users solely to deliver the conversational assistance services covered by the main contract. Processing continues for the duration of the contract and ceases upon its expiry or termination.

## Categories of data processed

- End-user identification data (name, surname, email address, phone number) where provided during the conversation.
- Conversation content of the assistance sessions.
- Technical session metadata (timestamps, anonymous session identifiers).

Special-category data (Art. 9 GDPR), including health data, may be processed where the end-customer operates in the medical sector. Automatic redaction covers only email addresses and phone numbers; names, symptoms and other text typed in chat may reach the language model (DeepInfra, primary, and Together.ai, backup, United States) under Standard Contractual Clauses. The Partner and the end-customer must record this in the notice to data subjects and, where required, in a DPIA.

## Controller instructions

The Partner processes data exclusively according to the Controller's documented instructions and does not use them for its own purposes. Any further processing requires written instruction from the Controller.

## Security measures (Art. 32 GDPR)

The Partner implements appropriate technical and organisational measures, including:

- Encryption in transit (TLS 1.2+) and at rest (AES-256).
- Access to data limited to authorised personnel on a need-to-know basis.
- Conversation logs are retained for the end-customer's sector period (medical: 24 months from the conversation; hotel, restaurant, B&B and beauty: 12 months from the appointment or conversation; general assistance: 6 months from the conversation), then deleted, unless a legal obligation requires otherwise.
- Breach notification to the Controller within 48 hours of discovery.

## Sub-processors

The Partner is authorised to engage the Sub-processor named above for technical infrastructure. Changes to sub-processors will be communicated to the Controller with 30 days' notice; the Controller may object in writing within that period.

## Data subject rights

The Partner assists the Controller in fulfilling data subject requests (access, rectification, erasure, portability, objection) within GDPR timeframes, and in any case within 5 business days of receipt.

## Return and deletion of data

Upon contract termination, the Partner shall, at the Controller's choice, return or securely delete all personal data processed on its behalf, providing written confirmation of deletion within 30 days.

## Audit

The Controller has the right to verify compliance with this agreement, including through independent audits, with at least 15 business days' written notice. Audit costs are borne by the Controller.

## Extra-EU transfers

The Partner will not transfer personal data outside the European Economic Area without the Controller's prior written authorisation and appropriate safeguards under Arts. 46-49 GDPR. This written authorisation is hereby given for DeepInfra, Inc. and Together Computer, Inc. (Together.ai) on the basis of Standard Contractual Clauses (SCCs).

## Liability

The parties are liable to data subjects and supervisory authorities under Arts. 82-83 GDPR according to their respective roles.

## Jurisdiction

The courts of [●] shall have jurisdiction over any dispute arising from this agreement, without prejudice to mandatory rules and EU jurisdiction rules.

---
*Version 1.0 — [date]*
$bodenie$::text AS body) v
WHERE NOT EXISTS (
  SELECT 1 FROM contract_templates WHERE type = 'DPA' AND version = 1 AND locale = 'en-IE'
);

INSERT INTO contract_templates (type, version, locale, title, body_markdown, body_sha256, published_at)
SELECT 'DPA', 1, 'es-ES', 'Acuerdo de Encargo del Tratamiento de Datos (DPA) — Anexo 3', v.body,
       encode(sha256(convert_to(v.body, 'UTF8')), 'hex'), NULL
FROM (SELECT $bodeses$# Acuerdo de Encargo del Tratamiento de Datos (DPA) — Anexo 3
**conforme al art. 28 del Reglamento (UE) 2016/679 (RGPD)**

## Partes

**Responsable del tratamiento:** el Cliente final que activa el servicio Telemaco a través del Partner.

**Encargado del tratamiento:** {{reseller_legal_name}}, con domicilio en {{reseller_address}}, NIF/IVA {{reseller_vat}} — en adelante "Partner".

**Subencargado:** [Telemaco / ChatChat — entidad contratante por confirmar], [domicilio] — que presta la infraestructura técnica.

## Objeto y duración

El Partner trata datos personales de los usuarios finales del Cliente exclusivamente para prestar los servicios de asistencia conversacional objeto del contrato principal. El tratamiento tiene la duración del contrato y cesa con su vencimiento o resolución.

## Categorías de datos tratados

- Datos de identificación del usuario final (nombre, apellidos, correo electrónico, teléfono) cuando se faciliten durante la conversación.
- Contenido de las conversaciones de asistencia.
- Metadatos técnicos de sesión (marcas de tiempo, identificadores anónimos de sesión).

Pueden tratarse categorías especiales (art. 9 RGPD), incluidos datos de salud, si el cliente final opera en el sector médico. La redacción automática cubre solo correo y teléfonos; nombres, síntomas y otro texto escrito en el chat pueden llegar al modelo lingüístico (DeepInfra, principal, y Together.ai, reserva, Estados Unidos) con Cláusulas contractuales tipo. El Partner y el cliente final deben declararlo en la información a los interesados y, si procede, en una EIPD.

## Instrucciones del Responsable

El Partner trata los datos exclusivamente según las instrucciones documentadas del Responsable y no los utiliza para fines propios. Cualquier tratamiento adicional requiere instrucción escrita del Responsable.

## Medidas de seguridad (art. 32 RGPD)

El Partner adopta medidas técnicas y organizativas adecuadas, entre ellas:

- Cifrado en tránsito (TLS 1.2+) y en reposo (AES-256).
- Acceso a los datos limitado al personal autorizado y estrictamente necesario.
- Los registros de conversación se conservan según el plazo del sector del cliente final (médico: 24 meses desde la conversación; hotel, restaurante, B&B y belleza: 12 meses desde la cita o la conversación; asistencia general: 6 meses desde la conversación) y luego se suprimen, salvo obligación legal.
- Notificación de violaciones de seguridad al Responsable en un plazo de 48 horas desde su detección.

## Subencargados

El Partner está autorizado a recurrir al Subencargado indicado para la infraestructura técnica. Los cambios de subencargados se comunicarán al Responsable con 30 días de preaviso; el Responsable podrá oponerse por escrito en ese plazo.

## Derechos de los interesados

El Partner asiste al Responsable en la atención de las solicitudes de los interesados (acceso, rectificación, supresión, portabilidad, oposición) dentro de los plazos del RGPD y, en todo caso, en un máximo de 5 días hábiles desde su recepción.

## Devolución y supresión de los datos

Al término del contrato, el Partner, a elección del Responsable, devolverá o suprimirá de forma segura todos los datos personales tratados por su cuenta, con confirmación escrita de la supresión en un plazo de 30 días.

## Auditoría

El Responsable tiene derecho a verificar el cumplimiento de este acuerdo, también mediante auditorías independientes, con un preaviso escrito de al menos 15 días hábiles. Los costes de la auditoría corren a cargo del Responsable.

## Transferencias fuera de la UE

El Partner no transferirá datos personales fuera del Espacio Económico Europeo sin autorización previa y escrita del Responsable ni sin las garantías adecuadas conforme a los arts. 46 a 49 RGPD. La autorización escrita se otorga aquí para DeepInfra, Inc. y Together Computer, Inc. (Together.ai) sobre la base de las Cláusulas Contractuales Tipo (SCC).

## Responsabilidad

Las partes responden ante los interesados y las autoridades de control conforme a los arts. 82 y 83 RGPD según sus respectivos ámbitos.

## Jurisdicción

Los tribunales de [●] serán competentes para cualquier controversia derivada de este acuerdo, sin perjuicio de las normas imperativas y de las reglas de competencia judicial de la UE.

---
*Versión 1.0 — [fecha]*
$bodeses$::text AS body) v
WHERE NOT EXISTS (
  SELECT 1 FROM contract_templates WHERE type = 'DPA' AND version = 1 AND locale = 'es-ES'
);

INSERT INTO contract_templates (type, version, locale, title, body_markdown, body_sha256, published_at)
SELECT 'DPA', 1, 'fr-BE', 'Accord de traitement des données (DPA) — Annexe 3', v.body,
       encode(sha256(convert_to(v.body, 'UTF8')), 'hex'), NULL
FROM (SELECT $bodfrbe$# Accord de traitement des données (DPA) — Annexe 3
**conformément à l’article 28 du Règlement (UE) 2016/679 (RGPD)**

## Parties

**Responsable de traitement :** le Client final qui active le service Telemaco par l’intermédiaire du Partenaire.

**Sous-traitant :** {{reseller_legal_name}}, dont le siège est {{reseller_address}}, TVA {{reseller_vat}} — ci-après « Partenaire ».

**Sous-traitant ultérieur :** [Telemaco / ChatChat — entité contractante à confirmer], [adresse] — qui fournit l’infrastructure technique.

## Objet et durée

Le Partenaire traite les données personnelles des utilisateurs finaux du Client exclusivement pour fournir les services d’assistance conversationnelle objet du contrat principal. Le traitement a la durée du contrat et cesse à son expiration ou à sa résiliation.

## Catégories de données traitées

- Données d’identification de l’utilisateur final (nom, prénom, adresse e-mail, numéro de téléphone) lorsqu’elles sont fournies au cours de la conversation.
- Contenu des conversations d’assistance.
- Métadonnées techniques de session (horodatages, identifiants de session anonymes).

Des données de catégories particulières (art. 9 RGPD), y compris des données de santé, peuvent être traitées si le client final exerce dans le secteur médical. La rédaction automatique ne couvre que les e-mails et les numéros de téléphone ; noms, symptômes et autre texte saisi dans le chat peuvent atteindre le modèle linguistique (DeepInfra, principal, et Together.ai, secours, États-Unis) sous clauses contractuelles types. Le Partenaire et le client final doivent le déclarer dans l’information aux personnes et, le cas échéant, dans une AIPD.

## Instructions du Responsable de traitement

Le Partenaire traite les données exclusivement selon les instructions documentées du Responsable de traitement et ne les utilise pas pour ses propres finalités. Tout traitement ultérieur requiert une instruction écrite du Responsable de traitement.

## Mesures de sécurité (art. 32 RGPD)

Le Partenaire met en œuvre des mesures techniques et organisationnelles appropriées, notamment :

- Chiffrement en transit (TLS 1.2+) et au repos (AES-256).
- Accès aux données limité au personnel autorisé et strictement nécessaire.
- Les journaux de conversation sont conservés selon le délai sectoriel du client final (médical : 24 mois à compter de la conversation ; hôtel, restaurant, B&B et beauté : 12 mois à compter du rendez-vous ou de la conversation ; assistance générale : 6 mois à compter de la conversation), puis supprimés, sauf obligation légale.
- Notification de toute violation au Responsable de traitement dans les 48 heures suivant sa découverte.

## Sous-traitants ultérieurs

Le Partenaire est autorisé à recourir au sous-traitant ultérieur désigné ci-dessus pour l’infrastructure technique. Tout changement est communiqué au Responsable de traitement avec un préavis de 30 jours ; celui-ci peut s’y opposer par écrit dans ce délai.

## Droits des personnes concernées

Le Partenaire assiste le Responsable de traitement pour répondre aux demandes des personnes concernées (accès, rectification, effacement, portabilité, opposition) dans les délais du RGPD et, en tout état de cause, dans un délai de 5 jours ouvrables à compter de leur réception.

## Restitution et suppression des données

À l’issue du contrat, le Partenaire, au choix du Responsable de traitement, restitue ou supprime de manière sécurisée toutes les données personnelles traitées pour son compte, et en atteste par écrit dans un délai de 30 jours.

## Audit

Le Responsable de traitement a le droit de vérifier le respect du présent accord, y compris par des audits indépendants, moyennant un préavis écrit d’au moins 15 jours ouvrables. Les frais d’audit sont à sa charge.

## Transferts hors UE

Le Partenaire ne transfère pas de données personnelles hors de l’Espace économique européen sans l’autorisation écrite préalable du Responsable de traitement et sans les garanties appropriées prévues aux articles 46 à 49 du RGPD. L’autorisation écrite est donnée par les présentes pour DeepInfra, Inc. et Together Computer, Inc. (Together.ai) sur la base des clauses contractuelles types (CCT).

## Responsabilité

Les parties répondent envers les personnes concernées et les autorités de contrôle conformément aux articles 82 et 83 du RGPD, selon leurs rôles respectifs.

## Juridiction

Les tribunaux de [●] sont compétents pour tout litige relatif au présent accord, sans préjudice des règles impératives et des règles de compétence de l’Union.

---
*Version 1.0 — [date]*
$bodfrbe$::text AS body) v
WHERE NOT EXISTS (
  SELECT 1 FROM contract_templates WHERE type = 'DPA' AND version = 1 AND locale = 'fr-BE'
);

INSERT INTO contract_templates (type, version, locale, title, body_markdown, body_sha256, published_at)
SELECT 'DPA', 1, 'fr-FR', 'Accord de traitement des données (DPA) — Annexe 3', v.body,
       encode(sha256(convert_to(v.body, 'UTF8')), 'hex'), NULL
FROM (SELECT $bodfrfr$# Accord de traitement des données (DPA) — Annexe 3
**conformément à l’article 28 du Règlement (UE) 2016/679 (RGPD)**

## Parties

**Responsable de traitement :** le Client final qui active le service Telemaco par l’intermédiaire du Partenaire.

**Sous-traitant :** {{reseller_legal_name}}, dont le siège est {{reseller_address}}, TVA {{reseller_vat}} — ci-après « Partenaire ».

**Sous-traitant ultérieur :** [Telemaco / ChatChat — entité contractante à confirmer], [adresse] — qui fournit l’infrastructure technique.

## Objet et durée

Le Partenaire traite les données personnelles des utilisateurs finaux du Client exclusivement pour fournir les services d’assistance conversationnelle objet du contrat principal. Le traitement a la durée du contrat et cesse à son expiration ou à sa résiliation.

## Catégories de données traitées

- Données d’identification de l’utilisateur final (nom, prénom, adresse e-mail, numéro de téléphone) lorsqu’elles sont fournies au cours de la conversation.
- Contenu des conversations d’assistance.
- Métadonnées techniques de session (horodatages, identifiants de session anonymes).

Des données de catégories particulières (art. 9 RGPD), y compris des données de santé, peuvent être traitées si le client final exerce dans le secteur médical. La rédaction automatique ne couvre que les e-mails et les numéros de téléphone ; noms, symptômes et autre texte saisi dans le chat peuvent atteindre le modèle linguistique (DeepInfra, principal, et Together.ai, secours, États-Unis) sous clauses contractuelles types. Le Partenaire et le client final doivent le déclarer dans l’information aux personnes et, le cas échéant, dans une AIPD.

## Instructions du Responsable de traitement

Le Partenaire traite les données exclusivement selon les instructions documentées du Responsable de traitement et ne les utilise pas pour ses propres finalités. Tout traitement ultérieur requiert une instruction écrite du Responsable de traitement.

## Mesures de sécurité (art. 32 RGPD)

Le Partenaire met en œuvre des mesures techniques et organisationnelles appropriées, notamment :

- Chiffrement en transit (TLS 1.2+) et au repos (AES-256).
- Accès aux données limité au personnel autorisé et strictement nécessaire.
- Les journaux de conversation sont conservés selon le délai sectoriel du client final (médical : 24 mois à compter de la conversation ; hôtel, restaurant, B&B et beauté : 12 mois à compter du rendez-vous ou de la conversation ; assistance générale : 6 mois à compter de la conversation), puis supprimés, sauf obligation légale.
- Notification de toute violation au Responsable de traitement dans les 48 heures suivant sa découverte.

## Sous-traitants ultérieurs

Le Partenaire est autorisé à recourir au sous-traitant ultérieur désigné ci-dessus pour l’infrastructure technique. Tout changement est communiqué au Responsable de traitement avec un préavis de 30 jours ; celui-ci peut s’y opposer par écrit dans ce délai.

## Droits des personnes concernées

Le Partenaire assiste le Responsable de traitement pour répondre aux demandes des personnes concernées (accès, rectification, effacement, portabilité, opposition) dans les délais du RGPD et, en tout état de cause, dans un délai de 5 jours ouvrables à compter de leur réception.

## Restitution et suppression des données

À l’issue du contrat, le Partenaire, au choix du Responsable de traitement, restitue ou supprime de manière sécurisée toutes les données personnelles traitées pour son compte, et en atteste par écrit dans un délai de 30 jours.

## Audit

Le Responsable de traitement a le droit de vérifier le respect du présent accord, y compris par des audits indépendants, moyennant un préavis écrit d’au moins 15 jours ouvrables. Les frais d’audit sont à sa charge.

## Transferts hors UE

Le Partenaire ne transfère pas de données personnelles hors de l’Espace économique européen sans l’autorisation écrite préalable du Responsable de traitement et sans les garanties appropriées prévues aux articles 46 à 49 du RGPD. L’autorisation écrite est donnée par les présentes pour DeepInfra, Inc. et Together Computer, Inc. (Together.ai) sur la base des clauses contractuelles types (CCT).

## Responsabilité

Les parties répondent envers les personnes concernées et les autorités de contrôle conformément aux articles 82 et 83 du RGPD, selon leurs rôles respectifs.

## Juridiction

Les tribunaux de [●] sont compétents pour tout litige relatif au présent accord, sans préjudice des règles impératives et des règles de compétence de l’Union.

---
*Version 1.0 — [date]*
$bodfrfr$::text AS body) v
WHERE NOT EXISTS (
  SELECT 1 FROM contract_templates WHERE type = 'DPA' AND version = 1 AND locale = 'fr-FR'
);

INSERT INTO contract_templates (type, version, locale, title, body_markdown, body_sha256, published_at)
SELECT 'DPA', 1, 'nl-BE', 'Verwerkersovereenkomst (DPA) — Bijlage 3', v.body,
       encode(sha256(convert_to(v.body, 'UTF8')), 'hex'), NULL
FROM (SELECT $bodnlbe$# Verwerkersovereenkomst (DPA) — Bijlage 3
**overeenkomstig artikel 28 van Verordening (EU) 2016/679 (AVG)**

## Partijen

**Verwerkingsverantwoordelijke:** de eindklant die de Telemaco-dienst via de Partner activeert.

**Verwerker:** {{reseller_legal_name}}, gevestigd te {{reseller_address}}, btw {{reseller_vat}} — hierna "Partner".

**Subverwerker:** [Telemaco / ChatChat — contracterende entiteit te bevestigen], [adres] — die de technische infrastructuur levert.

## Onderwerp en duur

De Partner verwerkt persoonsgegevens van de eindgebruikers van de Klant uitsluitend om de conversationele ondersteuningsdiensten te leveren die onder de hoofdovereenkomst vallen. De verwerking duurt zolang de overeenkomst en eindigt bij afloop of beëindiging ervan.

## Categorieën van verwerkte gegevens

- Identificatiegegevens van de eindgebruiker (naam, voornaam, e-mailadres, telefoonnummer) indien verstrekt tijdens het gesprek.
- Inhoud van de ondersteuningsgesprekken.
- Technische sessiemetadata (tijdstempels, anonieme sessie-identificatoren).

Bijzondere categorieën van gegevens (art. 9 AVG), waaronder gezondheidsgegevens, kunnen worden verwerkt als de eindklant in de medische sector actief is. Automatische redactie dekt alleen e-mailadressen en telefoonnummers; namen, symptomen en andere in de chat getypte tekst kunnen het taalmodel (DeepInfra, primair, en Together.ai, reserve, VS) bereiken onder standaardcontractbepalingen. De Partner en de eindklant moeten dit vermelden in de informatie aan betrokkenen en, indien nodig, in een DPIA.

## Instructies van de Verwerkingsverantwoordelijke

De Partner verwerkt de gegevens uitsluitend volgens de gedocumenteerde instructies van de Verwerkingsverantwoordelijke en gebruikt ze niet voor eigen doeleinden. Elke verdere verwerking vereist een schriftelijke instructie van de Verwerkingsverantwoordelijke.

## Beveiligingsmaatregelen (art. 32 AVG)

De Partner treft passende technische en organisatorische maatregelen, waaronder:

- Versleuteling tijdens transport (TLS 1.2+) en in rust (AES-256).
- Toegang tot de gegevens beperkt tot gemachtigd personeel op basis van need-to-know.
- Gespreklogs worden bewaard volgens de sectortermijn van de eindklant (medisch: 24 maanden vanaf het gesprek; hotel, restaurant, B&B en beauty: 12 maanden vanaf de afspraak of het gesprek; algemene ondersteuning: 6 maanden vanaf het gesprek) en daarna verwijderd, tenzij de wet anders vereist.
- Melding van inbreuken aan de Verwerkingsverantwoordelijke binnen 48 uur na ontdekking.

## Subverwerkers

De Partner is gemachtigd de hierboven vermelde Subverwerker in te schakelen voor de technische infrastructuur. Wijzigingen van subverwerkers worden aan de Verwerkingsverantwoordelijke meegedeeld met 30 dagen opzegtermijn; deze kan binnen die termijn schriftelijk bezwaar maken.

## Rechten van betrokkenen

De Partner helpt de Verwerkingsverantwoordelijke bij het afhandelen van verzoeken van betrokkenen (inzage, rectificatie, wissing, overdraagbaarheid, bezwaar) binnen de termijnen van de AVG en in elk geval binnen 5 werkdagen na ontvangst.

## Teruggave en verwijdering van gegevens

Na beëindiging van de overeenkomst bezorgt de Partner, naar keuze van de Verwerkingsverantwoordelijke, alle voor hem verwerkte persoonsgegevens terug of wist ze veilig, met schriftelijke bevestiging van de wissing binnen 30 dagen.

## Audit

De Verwerkingsverantwoordelijke heeft het recht de naleving van deze overeenkomst te controleren, ook via onafhankelijke audits, met een schriftelijke kennisgeving van ten minste 15 werkdagen. De auditkosten komen ten laste van de Verwerkingsverantwoordelijke.

## Doorgifte buiten de EU

De Partner geeft geen persoonsgegevens door buiten de Europese Economische Ruimte zonder voorafgaande schriftelijke toestemming van de Verwerkingsverantwoordelijke en zonder passende waarborgen overeenkomstig de artikelen 46 tot 49 AVG. Deze schriftelijke toestemming geldt hierbij voor DeepInfra, Inc. en Together Computer, Inc. (Together.ai) op basis van de standaardcontractbepalingen (SCC).

## Aansprakelijkheid

De partijen zijn tegenover betrokkenen en toezichthoudende autoriteiten aansprakelijk overeenkomstig de artikelen 82 en 83 AVG, volgens hun respectieve rol.

## Bevoegde rechtbank

De rechtbanken van [●] zijn bevoegd voor elk geschil dat uit deze overeenkomst voortvloeit, onverminderd dwingende regels en de Europese bevoegdheidsregels.

---
*Versie 1.0 — [datum]*
$bodnlbe$::text AS body) v
WHERE NOT EXISTS (
  SELECT 1 FROM contract_templates WHERE type = 'DPA' AND version = 1 AND locale = 'nl-BE'
);

SELECT locale, published_at, left(body_sha256, 8) AS sha, length(body_markdown) AS len,
       encode(sha256(convert_to(body_markdown, 'UTF8')), 'hex') = body_sha256 AS hash_ok
  FROM contract_templates WHERE type = 'DPA' ORDER BY locale;
COMMIT;
