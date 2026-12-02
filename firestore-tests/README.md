# Firestore rules tests

`rules.test.js` loads `../firestore.rules` into the Firestore emulator and checks which reads and
writes are allowed for signed-out users, owners and other users, and which documents pass. Each
case is derived from the rules file and the models it names (`model/StoredBook.kt`,
`model/MSession.kt`, `model/MUser.kt`, `model/TextLimits.kt`). These tests are not part of the
Gradle build or CI.

## Requirements

- Node.js 24.12 or later (for `@firebase/rules-unit-testing` 6.x)
- Java (the Firestore emulator is a Java program; any recent JDK or JRE works)
- Firebase CLI on your `PATH` (`npm i -g firebase-tools`)

The emulator only runs locally against the project id `demo-inkle`. It doesn't need a Firebase
login, and nothing here touches a real project.

## Run

From this folder:

```bash
npm install
firebase emulators:exec --only firestore --project demo-inkle "npm test"
```

The first run downloads the emulator jar, which needs network access. `emulators:exec` starts the
emulator, runs `npm test`, and shuts the emulator down.

## Notes

- These tests only need the emulator. Don't point them at a real project, and don't deploy rules
  from this folder.
- If a rule changes, update the matching case here. A failing case means either the rules or the
  model has drifted from the other.
