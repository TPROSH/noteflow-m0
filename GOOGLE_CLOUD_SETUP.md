# Google Cloud Console Setup for Student Notes (Drive REST API v3 + KRG Sync)

Student Notes uses **Google Identity `AuthorizationClient`** (`drive.file` scope) and the **Google Drive REST API v3** (`https://www.googleapis.com/drive/v3/files`). No deprecated `play-services-drive` or `GoogleSignInClient` APIs are used.

## 1. Enable the Google Drive API
1. Open [Google Cloud Console](https://console.cloud.google.com/) and select your project.
2. Go to **APIs & Services -> Library**.
3. Search for **Google Drive API** and click **Enable**.

## 2. Configure the OAuth Consent Screen
1. Go to **Google Auth Platform -> Audience / OAuth consent screen**.
2. Set User Type to **External** (Testing mode) and add your personal Google account under **Test users**.
3. Under **Data Access / Scopes**, add:
   - `https://www.googleapis.com/auth/drive.file`

## 3. Register the Android OAuth Client ID
1. Go to **Google Auth Platform -> Clients -> Create Client -> Android**.
2. Enter the exact package name and permanent debug keystore SHA-1:
   - **Package name:** `com.noteflow.m2`
   - **SHA-1 certificate fingerprint:** `7E:3E:29:E6:CC:51:10:B5:4B:AE:F9:AB:FC:FF:76:D9:46:97:79:B9`
3. Save. (An SHA-1 or package mismatch causes `ApiException: 10 (DEVELOPER_ERROR)` during Drive authorization.)

## 4. Resulting Google Drive Folder Layout
Once authorized in the app, Student Notes maintains a single root folder in your Google Drive:

```text
Student Notes/
  Exports/<Mirrored Folders>/<Notebook>.pdf
  Notebooks/library.json + <notebookId>.noteflow.zip
  KnowledgeGraph/knowledge_graph.json
```

`knowledge_graph.json` uses timestamp-based node/edge conflict resolution (`updatedAtMs` + `isDeleted` tombstones) so edits across sessions merge cleanly without overwriting newer concepts or relationships.
