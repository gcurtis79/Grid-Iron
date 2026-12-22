# Publishing checklist

Only the account owner can do these.

1. **Decide the permanent ID.** `com.gcurtis79.gridiron` can never change after the first upload, and it is public.
2. **Open a personal developer account** at play.google.com/console ($25, once). Pick the public developer name with care.
3. **Make the store key** on your own computer or server. Pick a strong password and back up `store.p12`:

       docker run --rm -it -v "$PWD:/k" eclipse-temurin:17 keytool -genkeypair \
         -keystore /k/store.p12 -storetype PKCS12 -alias upload \
         -keyalg RSA -keysize 4096 -validity 10950
       base64 -w0 store.p12

   In GitHub, open Settings > Secrets and variables > Actions. Add `STORE_KEY_BASE64` (the long text)
   and `STORE_KEY_PASSWORD`. To publish a release with a signed `.apk` and `.aab`, open Actions > Build APK > Run workflow.
   Other builds are tested but not published.
4. **Create the app in Play Console**, keep Play App Signing on, and paste in `listing.md`.
5. **Add the privacy policy link** in Play Console: https://github.com/gcurtis79/Grid-Iron/blob/main/PRIVACY.md
6. **Run a closed test** with at least 12 people opted in for 14 days in a row. Ask for a mix of phones and IronOS versions.
7. **Apply for production.**
