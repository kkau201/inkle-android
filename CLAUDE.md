# CLAUDE.md

## Project

inkle (`com.kaylakautai.inkle`) is a single-module Jetpack Compose reading app: Firebase Auth for sign-in (email + Google via Credential Manager), Firestore for users/books/sessions, and the Google Books API for search and book details.

## Commands

```bash
./gradlew -q :app:assembleDebug                   # build
./gradlew :app:testDebugUnitTest                  # all unit tests (what CI runs)
./gradlew :app:lintDebug                          # Android Lint (CI runs it too; baseline in app/lint-baseline.xml)
./gradlew :app:testDebugUnitTest --tests "com.kaylakautai.inkle.ui.session.SessionViewModelTest"
./gradlew :app:testDebugUnitTest --tests "*SessionViewModelTest.someTestName"
./gradlew :app:connectedDebugAndroidTest          # instrumented tests (needs device/emulator)
firebase deploy --only firestore:rules            # deploy firestore.rules
firebase deploy --only hosting                    # deploy hosting/public
```

CI (`.github/workflows/unit-tests.yml`) runs `:app:testDebugUnitTest` and then `:app:lintDebug` on JDK 21. Lint uses `app/lint-baseline.xml` so existing findings don't fail it; regenerate with `./gradlew :app:updateLintBaseline` after fixing or accepting issues. Lint isn't configured for warnings-as-errors, so only Error-severity issues fail.

## Secrets / config

- `secrets.properties` (root, not committed) holds `BOOKS_API_KEY`; Gradle injects it into `BuildConfig.BOOKS_API_KEY`. A key change needs a rebuild. Unit tests don't need it.
- The Books key is restricted to the app package + signing SHA-1. `BooksApiKeyInterceptor` sends `X-Android-Package` and `X-Android-Cert` (SHA-1 of the running APK's signature) on every request; a mismatch gives 403.
- `google-services.json` is committed and only covers Auth/Firestore.
- Dev login (debug builds only): `DEV_LOGIN_EMAIL` and `DEV_LOGIN_PASSWORD` in the same local secrets file make a long-press on the login screen's logo fill the form (`ui/login/DevLogin.kt`). It only fills; signing in is still the Login button. Use a throwaway test account. Release builds get empty values, and it's off if either is blank.
- The app backs up nothing, on purpose: `allowBackup="false"` plus exclude-everything rules in `res/xml/data_extraction_rules.xml` (Android 12+, cloud and device transfer) and `res/xml/backup_rules.xml` (Android 11 and lower). Data lives in Firestore; the rest on the device is device-specific. `BackupRulesTest` fails if an `<include>` is added or a section is left out.
- All dependency and plugin versions live in the version catalog `gradle/libs.versions.toml` (referenced as `libs.*` in the build files). Add or bump versions there, not inline.

## Architecture

**MVVM with a shared, activity-lifetime `AppUi`.** `MainActivity` hosts the nav graph and renders global UI from the `AppUi` flows (`common/AppUi.kt`, `@ActivityRetainedScoped`): full-screen loading, `InkleDialog`, toasts, the connection banner, and the stamp celebration overlay (`StampCelebrationViewModel`, activity-scoped because books can be finished from several screens).

- Every screen ViewModel extends `common/BaseViewModel`, which forwards `navigate`, `navigateBack`, `showDialog`, `showErrorDialog`, `showToast`, `showWriteToast`, `updateLoadingState` to the injected `AppUi`. ViewModels never touch the back stack. A ViewModel takes a `ViewModelServices` (the shared `AppUi` and a context for strings) and passes it to `BaseViewModel`, so there is no setup call before using any of this; anything else all screen ViewModels need goes in `ViewModelServices`.
- Navigation uses **Navigation 3**. Routes are `@Serializable` `NavKey`s in `nav/Routes.kt` (a route is also its own arguments). `InkleNavHost` keeps the saved back stack, maps each route to its screen in an `entryProvider`, and is the only code that changes the back stack. ViewModels call `navigate(NavigateTo(route, popCurrent, clearBackStack))` or `navigateBack()`; these go through `AppUi` into the `Navigator` queue (`nav/Navigator.kt`), which the host collects once. Back on the only screen left closes the app. A screen that needs its route's arguments gets its ViewModel by Hilt assisted injection (see `DetailsViewModel` and `DetailsScreen`).
- Screen packages under `ui/` follow `XScreen` (wiring, lifecycle) → `XContent` (stateless UI) → `XUiState` + `XViewModel`. Shared composables are in `ui/components`, theme tokens (`Ink`, `Muted`, spacing, fonts) in `ui/theme`. User-facing strings go in `res/values/strings.xml`; ViewModels resolve them via `BaseViewModel.getString` (backed by `ViewModelServices.context`).
- DI is Hilt (`di/AppModule`, `AuthModule`, `CoroutineModule`). Use `CoroutineDispatcherProvider` rather than hard-coded dispatchers so tests can swap it.

**Data layer.**
- `repo/FireRepository` owns Firestore. `startListening(userId)` keeps `user`, `savedBooks`, `sessions` `StateFlow`s live via snapshot listeners until `clearUserData`. Reads use `Source.CACHE` when offline.
- Writes go through `repo/FirestoreWrites.kt` (`awaitWrite` / `onWriteDone`) returning `WriteResult.SAVED` or `SAVED_OFFLINE`: offline (or after a 5s timeout) the write is treated as saved locally, since the Firestore Task never completes without the server. Show the result with `showWriteToast`.
- `repo/BookRepository` + `network/BookApi` (Retrofit) for Google Books, with an OkHttp disk cache and `CacheForOfflineInterceptor` so previously seen books work offline. `ConnectivityObserver` drives the connection banner.
- **Chapter summaries (Session tab).** A "Summarise a chapter" link under a Reading Google book (not manual, length known, page 20 to 90%) opens `ui/session/catchup/CatchUpSheet` (`CatchUpViewModel`). The reader types a chapter number, or a title for books that don't number them, and picks "just this chapter" or "up to it". The app never has the book's text, so a summary would come from an AI's general knowledge and can't be guaranteed spoiler-free: `CatchUpPolicy.checkReply` compares the AI's own report of where the chapter ends and how far its summary reaches with the reader's real position (3 points behind, nothing past 90%, high confidence only), `RecapGuard` checks the text, and anything held back falls back to the publisher's description. Only the title, authors, description, typed chapter and percentage are ever sent; the reader agrees to a spoiler and data warning on first use (`RecapAgreement`). The AI is Gemini through Firebase AI Logic on the Gemini Developer API's free tier (`FirebaseRecapGenerator`, model `gemini-3.8-flash`, structured JSON reply read by `parseChapterReply`), behind the fake-able `RecapGenerator`. App Check protects the project: `AppCheckSetup` is per build type (the debug provider in `src/debug`, which logs a debug token to register in the console, and Play Integrity in `src/release`, which needs the app registered there first). Replies are kept on the device (`RecapCache`, rechecked against the reader's position each time) and new requests are capped per day (`RecapQuota`) to protect the free tier, which is shared by every user of the project.
- **Scanning (Search tab).** Barcode: Google's code scanner (`ui/search/BarcodeScan.kt`, ISBN rules in `model/Isbn.kt`), then an `isbn:` query. Cover: a photo (camera into a cache `FileProvider` file, or the photo picker; no camera permission) is read by ML Kit text recognition through the `CoverTextReader` interface, and `ui/addbook/CoverText.kt` guesses title and author for a prefilled, editable form; `ui/addbook/CoverMatches.kt` looks the cover up in Google Books (the title alone, as Search does, with the guessed author only reordering) so the form can offer real matches, which are added with the same status dialog as Details (`ui/details/StatusPicker.kt`). The photo is deleted after reading. Both ML Kit modules are unbundled (Play services delivers them; the `DEPENDENCIES` meta-data in the manifest downloads them at install). ML Kit calls stay thin and untested; logic lives in the ViewModel and pure functions.
- **Manual books.** A book added by hand (`ui/addbook`) has no Google volume. Its `google_book_id` holds `manual:<uuid>` (`model/ManualBook.kt`), which keeps sessions, the shelf and `Details(bookId)` working with no rules change. `isManualBookId()` is the only check for it. Nothing may call Google Books with a saved id without checking it first; `DetailsViewModel` skips the network call and shows the saved copy (title, authors, page count only, as saved books store nothing else). Its title, authors and pages are fixed on the same Edit screen as status, rating and notes (`UpdateViewModel`, a "Book details" section shown only when `isManual`); a Google book's are never editable. How those fields are typed and checked is shared with the add form in `model/BookDetailsInput.kt` and `ui/components/AuthorsField.kt`.
- `auth/AuthRepository` wraps Firebase Auth; failures map to `AuthException`/`common/AuthFailureMessages`. Network/general errors use `common/ErrorType`.

**Firestore rules coupling.** `firestore.rules` validates whole documents on every write. Field names and limits in `model/StoredBook.kt` (e.g. `MAX_AUTHORS`, `MAX_PAGE`), `MSession`/`StoredSession`, `MUser`, and `model/TextLimits.kt` must match the rules. `MBook.toStoredDocument()` omits blank/placeholder values; `invalidStoredBookFields` finds legacy/placeholder fields that FireRepository removes so older documents become updatable again. When changing a stored field, update the model, the rules, and deploy the rules together.

## Testing

- Unit tests are JVM-only (`unitTests.isReturnDefaultValues = true`), using JUnit4, coroutines-test, MockK, MockWebServer.
- ViewModel tests extend `testing/BaseViewModelTest`, which provides `MainDispatcherRule`, a real `appUi`, `services()` (what ViewModels are constructed with), `collectNavigation`, `dialog()`, and `assertErrorDialog`.
- Firestore is faked with `testing/FakeFirestore` + `ImmediateTask`; auth with `auth/FakeAuthRepository` / `FakeGoogleIdTokenProvider`; also `FakeConnectivityObserver`, `FakeSharedPreferences`, `TestContext`, and `TestData` fixtures. Reuse these instead of new mocks.

## Working rules

- Never run `firebase deploy` or edit `secrets.properties` without asking first.
- After changes, run only the relevant test classes (`./gradlew :app:testDebugUnitTest --tests "*XViewModel*Test"`; the wildcard before `Test` also catches split classes like `UserViewModelAccountTest` / `UserViewModelProfileTest`), not the full suite. Don't run `connectedDebugAndroidTest` unless asked.
- Don't read `build/`, `.gradle/`, or KSP-generated code (`app/build/generated/ksp/`); build instead.
- For Compose, Material 3, Firebase, Hilt, or Navigation 3 APIs, use the `find-docs` skill (Context7) before writing code.
- Testing delete-account on a device or emulator: sign up a brand-new throwaway account first (for example `inkle-e2e-<timestamp>@example.com` with a random password). Never delete the dev login account or a real one. The app uses the real Firebase project, so if a test stops partway, remove the leftover test account.
- New screen = `XScreen` + `XViewModel` (extending `BaseViewModel`) + `XUiState`, with UI split into `XContent` when it isn't trivial, plus a `BaseViewModelTest` using the existing fakes.
  - Top-level destination: add a `@Serializable` route to `nav/Routes.kt` (a `data object`, or a `data class` when it takes arguments) and an `entry<Route> { XScreen() }` to `InkleNavHost`. Open it with `navigate(NavigateTo(Route))`. If the ViewModel needs the route's arguments, make it `@HiltViewModel(assistedFactory = …)` with an `@Assisted` route parameter, and create it in the screen with `hiltViewModel<VM, VM.Factory>(creationCallback = …)`.
  - Dashboard tab (like Home, Search, Session, User): add a `DashboardTab` entry in `DashboardScreen`. Tabs navigate like any other screen.
