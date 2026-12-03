# Jahreskalender – Android-App

Android-Hülle um die Web-App https://herbigithubgpt.github.io/Jahreskalender/ .
Die App lädt die Web-App; Updates der Web-App kommen automatisch, ohne neue APK.

* PDFs und Sicherungen landen in **Download/Jahreskalender**.
* Drucken über den Android-Druckdienst.
* Nach dem ersten Start auch offline nutzbar.
* Android 10 oder neuer.

Gebaut wird die APK mit GitHub Actions (`.github/workflows/apk.yml`).
Der Signierschlüssel liegt **nicht** im Repository, sondern in den GitHub-Secrets.
