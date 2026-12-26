# allege-photos — Spécifications

Compresse sans perte des JPEG et PNG téléchargés depuis Google Photos, afin de remplacer les originaux et de gagner de la place. 100 % local : aucune photo n'est envoyée, aucun compte à connecter.

- 2026-12-26 (création) :
  - **Pourquoi pas de remplacement automatique** : l'API Google Photos n'a aucune méthode de suppression, ne donne accès qu'aux contenus créés par l'application (depuis mars 2025), et le téléchargement par l'API Picker retire la géolocalisation. D'où le parcours manuel : album « À remplacer » → ZIP → outil → import → suppression des originaux.
  - **Entrées** : fichiers, dossier ou ZIP (ZIP64, stocké ou deflate), par bouton ou glisser-déposer. JSON et fichiers système ignorés. HEIC, vidéos et autres formats sont listés dans « À garder », jamais modifiés.
  - **JPEG** (`jpeg.js`, sans dépendance) : décodage des coefficients DCT quantifiés puis recodage progressif avec tables de Huffman optimales. Métadonnées recopiées à l'identique ; données après l'image (photo animée, carte HDR) conservées, décalages MPF corrigés. Refusés, donc gardés : fichiers tronqués, codage arithmétique, 12 bits, plus de 120 Mpx.
  - **PNG** : oxipng en WebAssembly (`vendor/oxipng`, issu de `@jsquash/oxipng` 2.3.0, Apache-2.0/MIT), niveau 2. PNG animés gardés.
  - **Vérification systématique** : chaque résultat est redécodé et comparé à l'original (coefficients JPEG, pixels PNG) ; au moindre écart, l'original est gardé.
  - **Traitement** : 1 à 4 workers selon les cœurs et la mémoire ; arrêt possible ; un worker en échec est remplacé.
  - **Tri** : « À remplacer » / « À garder » avec la raison. Réglages mémorisés (`allege-photos:v1`) : gain minimal (3 % par défaut), inclure les photos sans date EXIF (non par défaut, Google Photos pourrait mal les dater), laisser celles d'avant juin 2021 (non par défaut, mais avertissement car certaines ne comptent pas dans l'espace Google).
  - **Sortie** : sous-dossier horodaté via l'accès aux dossiers (Chrome, Edge), sinon ZIP d'environ 1 Go maximum. Noms d'origine, doublons suffixés « (2) ». Si la liste change après l'enregistrement, l'outil demande de réenregistrer avant toute suppression.
  - **Aperçu intégré (artefact)** : compression active, enregistrement désactivé.
  - **Tests** : `tests/unit/photos.test.js` (JPEG, EXIF, ZIP).
