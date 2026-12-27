# allege-videos — Spécifications

Application Android qui compresse des vidéos sur le téléphone. Rien n'est envoyé, aucun compte. L'interface est ici, la partie native et la génération de l'APK dans `allege-videos-android/`.

- 2026-12-27 (création) :
  - **Parcours** : choisir une ou plusieurs vidéos → régler le taux → compresser → résultat. Une seule page, trois écrans (`home`, `edit`, `run`).
  - **Taux** : curseur de −10 à −90 % par pas de 5, taille prévue par vidéo et gain total en direct. Au départ, le taux conseillé : le plus fort sans perte visible pour toute la sélection, sinon sans forte perte.
  - **Définition** : Auto (réduit en 1080p puis 720p seulement si cela limite la perte), Originale, 1080p, 720p. Jamais d'agrandissement.
  - **Risque de qualité** (`core.js`, fonctions pures) : bits par pixel visés comparés à un seuil HEVC ajusté selon la définition et la fluidité, en tenant compte du codec et du débit de la source. Trois niveaux : préservée, légère perte, forte perte. C'est une estimation, l'image n'est pas analysée.
  - **Avertissement** : encart rouge dès qu'une vidéo risque une forte perte (passer au taux conseillé ou retirer ces vidéos), puis confirmation au lancement.
  - **Originaux** : jamais modifiés ni supprimés. Copies dans `Movies/Allège vidéos`, suffixe `_allegee.mp4`. Une copie qui ne serait pas plus légère n'est pas enregistrée.
  - **Navigateur** : démonstration avec des vidéos fictives et lien vers l'APK (`native.js`).
  - **Tests** : `tests/unit/core.test.js`.
- 2026-12-27 (vidéos déjà allégées) : elles sont ignorées au moment du choix, avec un message et un bouton « Ajouter quand même ». Le sélecteur d'Android ne peut pas les masquer lui-même.
