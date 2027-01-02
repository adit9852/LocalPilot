<div align="center">

<img src="app/src/main/ic_launcher-playstore.png" width="120" alt="LocalPilot app icon">

# LocalPilot

**An Android voice assistant that runs its AI model on your phone.**

Ask it questions, or tell it to call someone, search YouTube, turn on the flashlight or take a screenshot.

![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?logo=jetpackcompose&logoColor=white)
![Model](https://img.shields.io/badge/Model-Gemma_4_E2B-0B7285)

[Demo](#demo) · [Features](#features) · [How it works](#how-it-works) · [Setup](#setup) · [Privacy](#privacy)

</div>

## Demo

<!--
  To embed the video: open this file on GitHub, click the pencil icon, and drag your .mp4 here.
  GitHub uploads it and adds a link. Keep that link on its own line, then delete this comment.
-->

## Screenshots

| Home | Chat | Listening | Bubble over another app |
|:---:|:---:|:---:|:---:|
| <img src="docs/images/home.png" width="200" alt="Home screen with suggested commands"> | <img src="docs/images/chat.png" width="200" alt="Chat with phone commands and an AI answer"> | <img src="docs/images/listening.png" width="200" alt="Rings rippling around the icon while listening"> | <img src="docs/images/bubble.png" width="200" alt="Floating bubble over another app"> |

## Features

- **On-device AI chat:** answers come from Gemma 4 E2B running on the phone through LiteRT-LM.
- **Voice control:** speak a command and see the words appear as you talk. Replies to spoken requests are read aloud.
- **Hands-free bubble:** a floating icon listens for commands while you use other apps. Tap it to pause, or drag it to the X to close it.
- **Forgiving contact search:** "Janvi" still finds "Jaanvi". If several people match, it asks which one.
- **Asks before calling:** a misheard name can't ring the wrong person.
- **Clear permissions:** the app explains why it needs each permission before Android asks.
- **Light and dark themes.**

### What you can say

| Action | Examples |
|---|---|
| Flashlight | "Turn on the flashlight" · "Torch off" · "Torch on karo" |
| Open an app | "Open WhatsApp" · "Launch Google Maps" |
| YouTube | "Open YouTube and search lo-fi" · "Play lo-fi on YouTube" |
| Google | "Open Google and search for cricket score" |
| Call | "Call Mum" · "Ayush ko call karo" · "Dial 98765 43210" |
| WhatsApp | "Send hi to Ayush on WhatsApp" · "Message Ayush saying I'm late" |
| Screenshot | "Take a screenshot" · "Search Google for cats and take a screenshot" |
| Anything else | Goes to Gemma: "Why is the sky blue?" |

## How it works

Common commands are matched with patterns, so they run without waiting for the model. Everything else goes to Gemma.

```mermaid
flowchart TD
    Voice["Voice"] --> Recognizer["Android speech recognizer"]
    Recognizer --> Matcher{"CommandMatcher: is it a phone command?"}
    Text["Typed message"] --> Matcher
    Matcher -->|Yes| Permission{"Permission needed?"}
    Permission -->|Missing| Popup["Explain and ask"]
    Popup -->|Allowed| Executor["ActionExecutor"]
    Permission -->|Ready| Executor
    Matcher -->|No| Gemma["Gemma 4 E2B on LiteRT-LM"]
    Executor --> Phone["Flashlight, apps, search, calls, WhatsApp, screenshots"]
    Phone --> Reply["Reply on screen, spoken if you used voice"]
    Gemma --> Reply
```

### Making a call

```mermaid
sequenceDiagram
    actor User
    participant App as LocalPilot
    participant Contacts
    participant Phone as Phone app
    User->>App: Call Ayush
    App->>Contacts: Find the closest name
    Contacts-->>App: Matching contacts
    alt One match
        App->>User: Call Ayush?
        User->>App: Call
        App->>Phone: Start the call
    else Several matches
        App->>User: Which one? Say the full name
    else No match
        App->>User: I couldn't find that contact
    end
```

### The hands-free bubble

```mermaid
stateDiagram-v2
    [*] --> Hidden: Turned on in setup
    Hidden --> Listening: Leave LocalPilot
    Listening --> Hidden: Open LocalPilot
    Listening --> Running: Command recognised
    Running --> Listening: Finished
    Listening --> Paused: Tap
    Paused --> Listening: Tap
    Listening --> [*]: Drag to X
    Paused --> [*]: Drag to X
```

The bubble ignores anything that isn't a command. It also stops listening during phone calls.

## Tech stack

| Part | Used |
|---|---|
| Language | Kotlin, coroutines and StateFlow |
| UI | Jetpack Compose with Material 3 |
| AI | [LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM) with Gemma 4 E2B, on the CPU |
| Voice | Android `SpeechRecognizer` and `TextToSpeech` |
| Background | Foreground service with an overlay window |
| Screenshots | Accessibility service |

## Setup

### You need

- A recent Android Studio that supports Android Gradle Plugin 9.5
- An Android phone. The app installs on Android 7.0 or newer, and screenshots need Android 9 or newer.
- About 6 GB free on the phone. The 2.6 GB model is packaged in the app, then copied to its storage on first launch.

### 1. Clone the project

```bash
git clone https://github.com/adit9852/LocalPilot.git
cd LocalPilot
```

### 2. Add the model

The model is too large for Git, so download it separately.

1. Download `gemma-4-E2B-it.litertlm` from [litert-community on Hugging Face](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm).
2. Create the folder `app/src/main/assets/`.
3. Put the file there without renaming it:

```text
app/src/main/assets/gemma-4-E2B-it.litertlm
```

### 3. Run it

Open the project in Android Studio, connect your phone and press **Run**. The first launch takes longer while the model is copied.

### 4. Turn on hands-free (optional)

Tap the setup button at the top right and turn on **Listen over other apps**.

### Run the tests

```bash
./gradlew testDebugUnitTest
```

On Windows, use `gradlew.bat testDebugUnitTest`.

## Permissions

| Permission | Why |
|---|---|
| Microphone | To hear what you say |
| Contacts | To find the person you want to call or message |
| Phone | To start a call after you confirm it |
| Show over other apps | To show the floating bubble |
| Accessibility service | To take a screenshot when you ask. It can't read your screen. |

Each one is optional. The features that don't need it keep working.

## Privacy

- Gemma runs on the phone, so your chats with it aren't sent to a server.
- LocalPilot has no account, analytics or backend.
- Voice input asks Android for offline recognition. Android's speech service handles the audio, so its behaviour depends on the phone.
- Google, YouTube and WhatsApp commands open those apps, which use the internet as usual.

## Project structure

```text
app/src/main/java/com/example/localpilot/
├── MainActivity.kt         App entry point
├── ComposeUi.kt            Home and chat screens
├── PermissionUi.kt         Setup sheet and permission popups
├── ChatViewModel.kt        App state, Gemma and message handling
├── ModelDownloader.kt      Copies the bundled model to app storage
├── VoiceController.kt      Speech to text, and text to speech
├── CommandMatcher.kt       Turns phrases into actions
├── ActionExecutor.kt       Runs those actions
├── ContactFinder.kt        Finds contacts, allowing for misspellings
├── HandsFree.kt            Hands-free setting
├── HandsFreeService.kt     Listens over other apps
├── OverlayWindows.kt       Bubble, message card and close target
├── BubbleView.kt           Draws the bubble
├── CloseTargetView.kt      Draws the X
├── WaveRings.kt            Voice ripple effect
├── ScreenshotService.kt    Takes screenshots
├── AppPermission.kt        Permissions and their reasons
└── Icons.kt                App icons
```

### Add a new command

1. Add an action to `DeviceAction` in `CommandMatcher.kt`.
2. Add the phrases that trigger it in the same file.
3. Handle it in `ActionExecutor.kt` and give it an icon in `Icons.kt`.
4. Add example phrases to `CommandMatcherTest.kt`.

## Known limits

- WhatsApp messages are typed for you, but you press send.
- YouTube opens the search results. It doesn't start a video.
- The bubble handles phone commands only. Questions for Gemma need the app open.
- Loud audio from a video can trigger a command while the bubble is listening.
- Constant listening uses extra battery.

## Roadmap

- [ ] Let Gemma choose actions, so "it's dark in here" turns on the flashlight
- [ ] Alarms, timers and volume
- [ ] Run the model on the GPU for faster replies

## Credits

- [Gemma](https://ai.google.dev/gemma) by Google DeepMind
- [LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM) by Google AI Edge

---

<div align="center">Built by <a href="https://github.com/adit9852">Aditya</a></div>
