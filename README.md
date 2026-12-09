<div align="center">

<img src="public/assets/aistudio/Sosia__Trova_i_tuoi_sosia_misava_a4470824.png" alt="Sosia — Trova i tuoi sosia nel mondo" width="100%" />

# Sosia

**Scopri chi ti assomiglia dall'altra parte del mondo grazie all'analisi facciale AI.**

[![Platform](https://img.shields.io/badge/Platform-Android%20(API%2024%2B)-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Firebase](https://img.shields.io/badge/Backend-Firebase%20%2B%20AI%20Logic-FFCA28?logo=firebase&logoColor=black)](https://firebase.google.com/)
[![Languages](https://img.shields.io/badge/Lingue-11%20supportate-0A84FF)](#-localizzazione)

[Sito Web](https://sosia.dynamick.it) · [Privacy Policy](https://sosia.dynamick.it/privacy.html) · [Eliminazione Account](https://sosia.dynamick.it/delete-account.html)

</div>

---

## 🎯 Scopo del progetto

**Sosia** è un'applicazione Android nativa sviluppata in **Kotlin** e **Jetpack Compose** pensata per rispondere a una curiosità universale: *esiste qualcuno dall'altra parte del pianeta con i miei stessi lineamenti?*

L'app combina l'analisi geometrica dei **landmark facciali** con l'**Intelligenza Artificiale generativa** per estrarre una firma facciale sintetica del volto, confrontare somiglianze in modo trasparente, esplorare un **Atlante Globale** di profili e permettere agli utenti di entrare in contatto tramite **chat 1-a-1**, mantenendo sempre la privacy e il controllo completo dei propri dati al centro dell'esperienza.

---

## 📱 Screenshot

<div align="center">

| Studio Landmark Facciali & Firma AI | Atlante Globale & Indice dei Sosia |
| :---: | :---: |
| <img src="public/assets/aistudio/Screenshot_2026-12-03-17-11-15-847_com.aistudio.sosia.krmvqx_6da47bb4.jpg" alt="Schermata Scansiona di Sosia con mappa a 9 landmark facciali e firma facciale AI" width="320" /> | <img src="public/assets/aistudio/Screenshot_20261203-145413_b58ad452.png" alt="Schermata Atlante Globale di Sosia con mappa mondiale interattiva e classifica somiglianze" width="320" /> |
| *Rilevamento geometrico a 9 nodi, analisi dei tratti e ritratto descrittivo generato dall'AI.* | *Mappa globale dei profili, filtri per somiglianza e percentuale di affinità in tempo reale.* |

</div>

---

## ⚙️ Come funziona

### 1. Accesso sicuro e gestione privacy
- Autenticazione con **Google Sign-In** tramite **Jetpack Credential Manager** e **Firebase Authentication**.
- Gestione del consenso pubblicitario e privacy conforme a GDPR/Play Policy tramite **Google UMP (User Messaging Platform)**.
- Selezione delle foto tramite **Android Photo Picker** (zero permessi invasivi sullo storage) o fotocamera in-app.

### 2. Scansione facciale e analisi AI
- Caricando o scattando un ritratto, Sosia calcola una **mappa geometrica a 9 nodi facciali** (proporzioni del viso, simmetria, occhi, naso, linea mandibolare).
- Genera una **Firma Facciale AI** e una scheda descrittiva dettagliata dei lineamenti.
- Supporta il **Confronto Doppio (Dual Comparison)** per mettere a confronto due foto e visualizzare il punteggio di affinità e il dettaglio delle singole metriche.

### 3. Atlante Globale dei Sosia
- Gli utenti possono scegliere (in modalità *opt-in*) di pubblicare il proprio profilo nell'**Atlante Globale** indicando città/paese.
- La mappa mondiale interattiva mostra la distribuzione dei profili e ordina automaticamente i match per percentuale di somiglianza, con filtri **Stesso sesso** e **Sesso opposto**.
- Per ogni match è possibile consultare un **approfondimento AI** che spiega i tratti comuni responsabili dell'affinità.

### 4. Chat 1-a-1 e sicurezza della community
- Messaggistica privata in tempo reale basata su **Cloud Firestore** per connettersi direttamente con i propri sosia.
- Strumenti integrati di moderazione e tutela: **segnalazione contenuti/utenti**, **blocco immediato** dei profili indesiderati e **cancellazione completa dell'account e di tutti i dati associati** direttamente dall'app.

### 5. Sistema Loyalty e fidelizzazione
- **Serie giornaliera (Check-in Streak)** con riepilogo visivo su 7 giorni e **Sosia del Giorno** dedicato.
- **Gradi e Badge** visibili nell'Atlante Globale (*Explorer*, *Seeker*, *Globetrotter*, *Legend*).
- **Ricompense progressive**: sblocco automatico degli approfondimenti AI sui match al salire di livello.
- **Promemoria locali opzionali** gestiti tramite **WorkManager** (con richiesta runtime di `POST_NOTIFICATIONS` su Android 13+) che evitano notifiche se il check-in giornaliero è già stato effettuato.

### 6. Pannello Admin e temi dinamici
- Dashboard amministrativa protetta per gestire **Feature Flags remoti** (inclusa l'attivazione/disattivazione del sistema Loyalty), moderare le segnalazioni e monitorare telemetria e utilizzo AI.
- Supporto a **3 Design System intercambiabili live** da remoto (*Sosia Editorial*, *Tinder*, *Matcha*).

---

## 🌍 Localizzazione

L'interfaccia di Sosia è completamente tradotta in **11 lingue**, incluso il supporto RTL per l'arabo:

`Italiano (it)` · `English (en)` · `Español (es)` · `Français (fr)` · `Deutsch (de)` · `Português (pt)` · `العربية (ar)` · `हिन्दी (hi)` · `日本語 (ja)` · `한국어 (ko)` · `简体中文 (zh-CN)`

---

## 🧱 Stack tecnologico e architettura

| Area | Tecnologie utilizzate |
| :--- | :--- |
| **Linguaggio & UI** | Kotlin, Jetpack Compose, Material Design 3, Edge-to-Edge, Layout adattivi (NavigationBar / NavigationRail) |
| **Architettura** | MVVM, `ViewModel`, `StateFlow`, Kotlin Coroutines, Repository pattern |
| **AI & Sicurezza** | Firebase AI Logic, Firebase App Check (Play Integrity / reCAPTCHA) |
| **Backend & Dati** | Firebase Authentication (Credential Manager), Cloud Firestore con regole zero-trust (`firestore.rules`) |
| **Background & Media** | AndroidX WorkManager, Coil, Android Photo Picker, Google Play Services Location |
| **Monetizzazione & Release** | Google AdMob + UMP, R8 minification & DEX obfuscation (`proguard-rules.pro`) |

---

## 📂 Struttura del repository

```text
.
├── app/
│   ├── build.gradle.kts                 # Configurazione Android, dipendenze, R8 e signing
│   ├── proguard-rules.pro               # Regole R8 per Firestore, WorkManager, Room e Credential Manager
│   └── src/main/
│       ├── AndroidManifest.xml          # Permessi a privilegio minimo e componenti app
│       ├── java/com/example/
│       │   ├── MainActivity.kt          # Shell adattiva, navigazione e orchestrazione flussi
│       │   ├── ads/                     # Integrazione AdMob e consenso UMP
│       │   ├── data/                    # Modelli, repository Firestore, AI e calcolatore Loyalty
│       │   ├── firebase/                # Auth (Credential Manager) e App Check
│       │   ├── loyalty/                 # Worker e scheduler notifiche giornaliere
│       │   └── ui/                      # ViewModel, schermate, componenti, icone vettoriali e temi
│       └── res/                         # Risorse grafiche e stringhe in 11 lingue
├── docs/                                # Sito statico, Privacy Policy e pagina cancellazione account
├── public/assets/aistudio/              # Banner e screenshot dell'applicazione
├── firestore.rules                      # Regole di sicurezza Cloud Firestore
├── firestore.test.js                    # Suite di test automatici per le regole Firestore
└── firebase-blueprint.json              # Schema documentato delle collezioni Firestore
```

---

## 🚀 Build e verifica locale

### Prerequisiti
- **Android Studio** recente (JDK 17+ / compileSdk 36)
- Progetto Firebase configurato (`app/google-services.json` e valori in `.env` seguendo `.env.example`)

### Comandi principali

```bash
# Build APK di debug
./gradlew :app:assembleDebug

# Build App Bundle di rilascio (con R8 e resource shrinking)
./gradlew :app:bundleRelease

# Test unitari locali
./gradlew :app:testDebugUnitTest
```

### Test delle regole Firestore

```bash
# Con emulatore Firestore attivo su 127.0.0.1:8085
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

---

## 🔒 Privacy e conformità

Sosia è progettata secondo principi di minimizzazione dei dati e trasparenza:
- La condivisione del profilo nell'Atlante Globale è **esplicitamente opt-in**.
- Nessun permesso ampio di lettura della galleria: viene utilizzato esclusivamente il **Photo Picker** di sistema.
- L'utente può rimuovere in qualsiasi momento il proprio profilo pubblico oppure eliminare definitivamente l'account e tutti i dati cloud dal pannello Profilo o tramite la pagina web dedicata: [sosia.dynamick.it/delete-account.html](https://sosia.dynamick.it/delete-account.html).
