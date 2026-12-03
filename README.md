# inkle

inkle is a reading app built to learn Firebase and Google Cloud: how to set up authentication and a database, then use them from an Android app. Sign-in uses Firebase Auth. Shelves, profiles, and saved books live in Firestore. Book search and details come from the Google Books API, which needs its own key restricted to this Android app. The Firebase key in `google-services.json` is only for Auth and Firestore.

`google-services.json` is part of the app and stays in git. `secrets.properties` is the Books API key and stays on your machine.

## Adding books

A book can reach the shelf four ways. The first needs a connection; the rest are for books Google doesn't have, or that are quicker to scan than to type.

- **Search** the Google Books catalogue by title or author.
- **Scan a barcode.** The camera icon at the end of the search field opens Google's code scanner and looks the ISBN up. A match opens its page; no match offers to add the book by hand.
- **Scan a cover.** Take a photo of the cover, or pick one from the gallery. Text recognition reads the title and author and fills in the add-a-book form, and the form first offers the matching Google Books results. Pick one to preview it, then **Add to shelf** to choose a status and save. The photo is only used to read the text and is deleted straight after.
- **Add it yourself.** Type a title, authors (each Enter makes a removable pill) and optionally the pages, and choose a status. It works offline and syncs later.

A book added by hand has no Google volume, so its id is `manual:<uuid>`. Its title, authors and pages can be fixed from the book's **Edit** screen, and everything else (sessions, status, notes, stamps) works as for any other book.

Both scanners come from Google Play services, so the app asks for no camera permission and needs a device or emulator with Play services. The scanner and text recognition modules are downloaded by Play services, and the manifest asks for them at install so the first scan doesn't wait. In the emulator, point the virtual scene camera at a barcode or cover image to try them.

## Books API key

1. In your Google Cloud project, enable **Books API**.
2. Create an API key.
3. Restrict it:
   - **Android apps:** package `com.kaylakautai.inkle` and the SHA-1 of the keystore that signs the build.
   - **API restrictions:** Books API only.
4. Put the key in `secrets.properties` at the project root:

```
BOOKS_API_KEY=your_key_here
```

5. Rebuild the app. Gradle copies the key into the build, so a running app does not see a change until the next build.

For a debug build, the SHA-1 comes from your local debug keystore:

```
keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android
```

A release build signed with another keystore needs its own SHA-1 row on the same key.

## Why the signing certificate is sent

Google accepts the key only from the Android app named in the restriction. Each Books request sends two headers:

- `X-Android-Package` is the app package name.
- `X-Android-Cert` is the SHA-1 of the certificate that signed the installed APK.

The app reads that signature at runtime and hashes it, so the value matches the build that is actually running. If either header does not match the Cloud Console row, Google returns 403.

## To do

- [x] Add Google auth
- [x] Add delete account (in app: Profile → Delete account)
- [ ] Add a web page or form for requesting account deletion (required by Google Play alongside the in-app option)
