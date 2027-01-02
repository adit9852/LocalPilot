<p align="center">
  <img src="app/src/main/ic_launcher-playstore.png" width="110" alt="LocalPilot icon">
</p>

<h1 align="center">LocalPilot</h1>

<p align="center">A voice assistant for Android that runs Gemma on the phone itself.</p>

<p align="center">
  <img src="docs/images/home.png" width="230" alt="Home screen">
  <img src="docs/images/chat.png" width="230" alt="Chat screen">
  <img src="docs/images/bubble.png" width="230" alt="Bubble over another app">
</p>

I can ask it a normal question and get an answer without internet, or tell it to do something on the phone: call someone, search YouTube, switch on the torch. There's also a small floating bubble, so it keeps taking commands while I'm in another app.

It's written in Kotlin with Jetpack Compose. The model is Gemma 4 E2B, running on the CPU through LiteRT-LM.

## Demo

<!-- Drag the demo .mp4 here in GitHub's editor, then delete this line. -->

## Things to try

```
turn on the flashlight
torch on karo
open youtube and search lo-fi
search cricket score on google
call mum
ayush ko call karo
send hi to ayush on whatsapp
take a screenshot
open google and search for cats and take a screenshot
```

Anything that doesn't look like a command goes to Gemma as a question.

## How it works

Running every sentence through a 2.6 GB model just to switch on a torch is slow, so commands never reach it. `CommandMatcher` checks the text against a set of patterns first. If one matches, `ActionExecutor` does the job straight away. If not, Gemma answers.

```mermaid
flowchart LR
    A[Voice or text] --> B{CommandMatcher}
    B -->|command| C[ActionExecutor]
    B -->|anything else| D[Gemma 4 E2B]
    C --> E[Torch, apps, calls, search]
    C --> F[Reply]
    D --> F
```

Names are the tricky part, because speech recognition spells them however it likes. `ContactFinder` allows a letter or two of difference, so "Janvi" still finds "Jaanvi". If more than one contact fits, it asks for the full name. It also asks before every call, since ringing the wrong person is worse than one extra tap.

The bubble is a foreground service with an overlay window. It only reacts to commands and ignores other talk. Tap it to pause, or drag it to the X to close it.

```mermaid
stateDiagram-v2
    [*] --> Listening: leave the app
    Listening --> Paused: tap
    Paused --> Listening: tap
    Listening --> [*]: drag to X
    Paused --> [*]: drag to X
```

## Running it

You'll need a recent Android Studio (the project uses AGP 9.5) and a phone with around 6 GB free. The model ships inside the app and gets copied to storage on first launch, so it takes up space twice.

```bash
git clone https://github.com/adit9852/LocalPilot.git
```

The model is too big for Git. Download `gemma-4-E2B-it.litertlm` from [Hugging Face](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm) and put it here, creating the `assets` folder if it isn't there:

```
app/src/main/assets/gemma-4-E2B-it.litertlm
```

Then run it from Android Studio. The first start is slow because of the copy.

For the bubble, tap the button at the top right of the app and turn on "Listen over other apps". Screenshots need Android 9+ and have to be switched on from the same screen, because Android only allows them through an accessibility service. That service can't read what's on your screen.

Command matching has unit tests:

```bash
./gradlew testDebugUnitTest
```

## What stays on the phone

Gemma runs locally and there's no backend, so chats aren't uploaded anywhere. Speech goes through Android's own recognizer. I ask it for offline mode, but how that behaves depends on the phone. Google, YouTube and WhatsApp commands open those apps, and they use the internet as usual.

## Not there yet

- WhatsApp messages get typed for you, but you still press send.
- YouTube opens the search results, it doesn't play the video.
- A loud video can set off the bubble.
- Gemma can't trigger actions yet, so "it's dark in here" won't turn on the torch. That's what I want to do next.

## Adding a command

Add the action and its phrases in `CommandMatcher.kt`, handle it in `ActionExecutor.kt`, and give it an icon in `Icons.kt`. Put a few example phrases in `CommandMatcherTest.kt` too.

---

Made by [Aditya](https://github.com/adit9852)
