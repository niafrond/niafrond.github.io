# allege-videos-android — Spécifications

Partie native d'`allege-videos` (Capacitor 8, Android 10 minimum). Le dossier `android/` est généré par `prepare.sh`, en local comme en CI, et n'est pas versionné.

- 2026-12-27 (création) :
  - **`VideoCompressorPlugin`** : sélecteur de fichiers du système (aucune autorisation de stockage), lecture des caractéristiques et de la miniature, lancement, arrêt, ouverture du résultat.
  - **`CompressService`** : service de premier plan (`mediaProcessing` dès Android 15, `dataSync` avant), une vidéo à la fois, continue application quittée, notification de progression. L'interface se resynchronise par `state()`.
  - **Encodage** : Media3 Transformer, HEVC si le téléphone a un encodeur matériel, sinon H.264. Piste audio recopiée quand le format le permet.
  - **Contrôles** : espace libre avant de commencer (le fichier existe deux fois pendant l'enregistrement), durée du résultat, taille inférieure à l'original.
  - **Dates** : `Mp4Dates` réécrit la date de tournage dans la copie pour qu'elle garde sa place dans la galerie. La position GPS, masquée par Android aux applications, peut être perdue.
  - **CI** (`apk-allegevideos.yml`) : `CompressTest` compresse une vraie vidéo dans un émulateur avant toute publication. APK signé avec la clé de Flash Guess, publié sur la release `apk-allege-videos` depuis `main`.
- 2026-12-27 (vidéos déjà allégées) : `History` retient la taille exacte des copies et des originaux traités. Une copie est aussi reconnue à son suffixe `_allegee`. Un original redevient proposé si sa copie est supprimée.
