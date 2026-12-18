# Study Saathi public website

Three static pages for the Android app's OAuth branding. No Firebase SDK, sign-in or data collection code is used by the site.

Deploy only hosting, not Firestore rules or other Firebase services:

```sh
npx firebase-tools login
npx firebase-tools hosting:sites:list --project study-saathi-cloud
npx firebase-tools deploy --only hosting --project study-saathi-cloud
```

Run at the repository root. Check that the named Hosting site belongs to the existing project and review any previous release before deploying. In authenticated Google Cloud Shell, use the preinstalled `firebase` command instead.

Expected paths after deployment:
- https://study-saathi-cloud.web.app/
- https://study-saathi-cloud.web.app/privacy.html
- https://study-saathi-cloud.web.app/terms.html

Verify successful responses and content before using them in the OAuth Branding page. Review the privacy policy against production data processing and configure a private privacy-support contact before public verification. Hosting itself does not verify domain ownership or approve the OAuth app.
