# Connectro Web & PWA (Vercel Ready)

This folder contains the browser & PWA version of **Connectro**, sharing the exact same Firebase Authentication, Cloud Firestore database, 24-hour Stories, Voice Messages, WebRTC Calling, and Admin Console as the Android app.

## Deploy to Vercel from GitHub
1. Push the repository to GitHub.
2. Import the repository in **Vercel** and click **Deploy** (the root `vercel.json` automatically runs `cd web && npm install && npm run build` and serves `web/dist`).
3. After Vercel gives you your domain (e.g. `connectro.vercel.app`), open **Firebase Console → Authentication → Settings → Authorized domains** and add that Vercel domain so Google Sign-In works in the browser.
