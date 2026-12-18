# suivi-psy — Spécifications

Carnet de bord quotidien pour un suivi psychologique : anxiété, sommeil, capacité à se mettre aux tâches importantes. 100 % local (`localStorage`, clé `suivi-psy:v1`), aucune requête réseau hors mesure d'audience.

- 2026-12-18 (création) :
  - Saisie du jour sans réfléchir : 3 questions à réponses toutes faites, un seul toucher chacune (re-toucher désélectionne). Anxiété (5 niveaux, de « Très calme » à « Très tendu »), sommeil (durée en 5 tranches + 3 choix de qualité), tâches importantes (5 niveaux, de « Impossible » à « Facile »).
  - Facultatif : repères du jour (pastilles, ajout de repères personnalisés) et note libre (enregistrement automatique).
  - Navigation jour précédent/suivant pour compléter un jour passé.
  - Onglet Tendances : 7/30/90 jours, un graphique par mesure (points quotidiens + moyenne glissante 7 jours pour lisser, moyenne de la période et écart avec la période précédente, infobulle au survol/toucher).
  - Onglet Journal : liste des jours (filtre « Avec note »), toucher pour rouvrir un jour ; export/import JSON ; « Tout effacer » en un clic avec bouton Annuler 8 s.
  - Thème clair/sombre automatique, PWA hors-ligne (`sw.js`).
  - Modèle d'une entrée : `a` (1-5), `s` (0-4, tranche d'heures), `q` (0-2), `d` (1-5), `tags[]`, `note`, `ts`.

- 2026-12-18 (refonte « Moodly », très coloré, thème clair uniquement) :
  - Pas de thème sombre. Fond crème avec dégradés vifs ; chaque carte a sa teinte (anxiété pêche, sommeil lavande, tâches menthe, repères/journal ciel), réponses sélectionnées en couleur pleine, pastilles multicolores. Police Plus Jakarta Sans.
  - Accueil : carte d'en-tête dégradée avec salutation, « météo intérieure » (soleil → averses selon l'anxiété du jour) et exercice « Respirer 1 minute » (6 cycles inspire 4 s / expire 6 s). Message bienveillant au retour après plusieurs jours d'absence.
  - Journal : questions guidées tournantes (« Qu'est-ce qui t'a fait sourire… »), bouton « Autre question ». Toutes les réponses restent facultatives.
  - Tendances : phrase de tendance sommeil ↔ énergie/anxiété (formulée comme tendance, jamais comme diagnostic ; affichée seulement avec ≥ 3 jours de bon et de mauvais sommeil et un écart ≥ 0,5), calendrier du mois coloré par anxiété (toucher un jour l'ouvre), jardin des 28 derniers jours (une plante par jour, qui grandit avec le nombre de réponses).
  - Non retenu : notes vocales, photos, compagnon virtuel (hors périmètre local et léger).

- 2026-12-18 (onboarding et indicateurs au choix) :
  - Au premier lancement (ou après « Tout effacer »), l'onboarding demande « Qu'est-ce que tu aimerais mieux comprendre de toi ? » avec des thèmes formulés en ressentis, sans aucun nom de trouble : Mon anxiété, Ma concentration, Mon moral et mes envies, Mes hauts et mes bas, Je ne sais pas encore. Plusieurs thèmes possibles ; mention « aucun diagnostic, ne remplace pas un avis médical ».
  - Chaque thème active des indicateurs adaptés (étape 2, modifiables un par un, au moins un indicateur hors sommeil) : anxiété (`a`), pensées en boucle (`r`), tensions du corps (`t`), tâches importantes (`d`), concentration (`f`), agitation intérieure (`g`), humeur bas↔haut (`m`), envie (`p`), énergie épuisement↔débordant (`e`), rythme des pensées lent↔rapide (`v`), irritabilité (`i`), sommeil (`s` + qualité `q`). Les échelles « à milieu normal » (`m`, `e`, `v`) couvrent les variations dans les deux sens.
  - Profil stocké dans `state.profile.ind` ; les données existantes sans profil reçoivent le profil par défaut `a`, `s`, `d` (sans onboarding). « Mes questions » dans le Journal rouvre l'étape 2. Le profil est exporté/importé avec les données.
  - Tout est générique : questions du jour, graphiques, calendrier (indicateur principal : anxiété, sinon humeur, sinon le premier ; palette neg/pos/mid), jardin (plante selon la part de questions répondues), tendance sommeil ↔ indicateurs (écart ≥ 0,6, 2 plus marqués).

- 2026-12-18 (rappels) :
  - Deux rappels réglables : midi (12:30 par défaut) et soir (20:00), le soir uniquement si rien n'a été saisi aujourd'hui (« saisi » = au moins une réponse). Réglés à l'étape 2 de l'onboarding (activés par défaut) puis dans la carte « Rappels » du Journal. Stockés dans `state.reminders` (`noon`, `eve`, `last`), exportés/importés.
  - Trois niveaux, car une app web sans serveur ne peut pas se réveiller fermée : (1) carte de rappel affichée sur l'écran Jour dès que l'heure est passée et que rien n'est saisi (disparaît dès la première réponse) ; (2) notification (API Notification via le service worker, `notificationclick` ramène l'app) vérifiée toutes les 30 s et au retour de l'onglet, une seule fois par rappel et par jour, permission demandée au clic ; (3) export `suivi-psy-rappels.ics` (deux événements quotidiens avec alarme) à importer dans l'agenda du téléphone pour une alarme garantie app fermée.

- 2026-12-18 (rappels par notifications seules, export PDF) :
  - Export agenda `.ics` retiré : les rappels passent uniquement par les notifications (plus la carte de rappel dans l'app).
  - Export PDF pour le psy (Journal > « Exporter en PDF pour mon psy », 30 ou 90 jours) : rapport A4 généré côté navigateur puis imprimé (« Enregistrer au format PDF ») avec synthèse (moyenne, min–max, nombre de réponses, évolution vs période précédente), repères les plus notés, courbes avec moyenne glissante 7 jours, journal jour par jour (réponses, repères, notes) et mention « observations personnelles, pas un diagnostic ». Feuille de style `@media print` dédiée, aucune donnée ne quitte l'appareil.

- 2026-12-18 (notes privées) :
  - Carte « Note privée » sur l'écran Jour, par jour, distincte de la note du journal. Jamais incluse dans le PDF ni dans l'export JSON (qui omet `priv` et `lock`) ; l'import l'ignore.
  - Stockage chiffré : AES-GCM 256, clé non extractable conservée dans IndexedDB (`suivi-psy-keys`), texte chiffré dans `state.priv[date] = {iv, ct}`. Aucun texte en clair dans `localStorage`.
  - Lecture soumise au déverrouillage du téléphone via WebAuthn (authentificateur de la plateforme, `userVerification: required` : empreinte, visage ou code). Activation au premier usage (création d'un identifiant, `state.lock.id`), puis déverrouillage à la demande. Reverrouillage automatique quand l'app passe en arrière-plan ou après 3 min sans saisie ; le texte clair n'existe qu'en mémoire pendant le déverrouillage.
  - Pas de repli par code intégré : sans https ni verrouillage du téléphone disponible, la carte indique que la fonction est indisponible. Le Journal affiche seulement l'étiquette « Note privée » sur les jours concernés. « Tout effacer » supprime aussi la clé (après le délai d'annulation de 8 s).

- 2026-12-18 (indicateurs complémentaires, onboarding en deux pages) :
  - Nouveaux indicateurs « complémentaires » (`EXTRA`) : moral (`o`), idées sombres (`x`), impulsivité (`u`), niveau d'activité/projets (`c`), vie sociale (`h`), relations (`l`), estime de soi (`z`), appétit (`y`), consommations (`k`). Les autres éléments du tableau de surveillance sont déjà couverts par les indicateurs principaux (humeur, énergie, sommeil, pensées en boucle et rythme des pensées, concentration, irritabilité).
  - Onboarding allégé : la page « Tes questions du jour » n'affiche que les questions des thèmes choisis (lien « Voir d'autres questions » pour le reste). Une seconde page « Pour affiner (facultatif) » liste les questions complémentaires ; elle est proposée d'office (bouton Continuer, avec option « Commencer sans questions complémentaires ») quand les choix évoquent des variations marquées (thème « Mes hauts et mes bas », ou ≥ 3 de humeur/énergie/rythme des pensées/irritabilité → pré-coche impulsivité, activité, vie sociale, estime de soi) ou un moral bas (thème « Mon moral et mes envies », ou humeur+envie+énergie → pré-coche moral, vie sociale, estime de soi, appétit). Sinon un lien « Questions complémentaires » y mène. Les idées sombres et les consommations ne sont jamais pré-cochées. « Mes questions » (Journal) garde la même page, sans suggestions.
  - Idées sombres : question sensible (opt-in). Réponse « Présentes » ou plus : carte bienveillante avec 3114 (24 h/24), 15/112 en danger immédiat et invitation à en parler au psy. Jamais mentionnée dans une notification, exclue des phrases de tendance.

- 2026-12-18 (renommage « Mood Track », verrouillage de l'app) :
  - Dossier `suivi-psy/` renommé `mood-track/` ; nom affiché « Mood Track » (titre, en-tête, manifeste, carte d'accueil du site `◐`, README). Descriptions neutres, sans mention de suivi psychologique. Icône plus discrète : anneau gris et point lavande sur fond ardoise. Les clés internes `suivi-psy:v1` (localStorage) et `suivi-psy-keys` (IndexedDB) sont conservées pour ne perdre aucune donnée existante.
  - Verrouillage de l'app : quand il est activé, l'écran de verrouillage neutre (« Mood Track », bouton Déverrouiller) remplace tout le contenu, qui n'est même pas présent dans le DOM tant qu'on n'a pas déverrouillé le téléphone (WebAuthn). Reverrouillage à chaque passage en arrière-plan et après 3 min sans toucher ; tentative de déverrouillage automatique à l'ouverture. Activé à la fin de l'onboarding (si le navigateur le permet), activable/désactivable dans le Journal (désactivation impossible tant que des notes privées existent). Les notes privées gardent leur propre déverrouillage (reverrouillage après 90 s sans saisie).
  - Sans https ni verrouillage du téléphone, l'app reste utilisable sans verrou, avec une mention dans le Journal. Les rappels continuent d'arriver app verrouillée (texte neutre, sans donnée).

- 2026-12-18 (notes dans le Journal) :
  - Sous chaque journée du Journal, la note du jour s'affiche en entier (plus de troncature). Les jours qui n'ont qu'une note privée figurent aussi dans la liste.
  - Notes privées : étiquette « Note privée » par défaut ; le bouton « Afficher les notes privées » (visible seulement si des notes privées existent et que le verrouillage est actif) demande le déverrouillage du téléphone, déchiffre toutes les notes et les affiche sous leur journée (bloc violet avec cadenas). Elles se recachent instantanément au moindre changement de menu, au verrouillage de l'app, au passage en arrière-plan, après 90 s sans toucher, ou via « Masquer les notes privées ». Elles restent hors PDF et hors export.

- 2026-12-18 (réglages) :
  - Bouton « Réglages » (engrenage) en haut à droite de chaque écran, route `#reglages`. L'écran regroupe les rappels (midi, soir, autorisation des notifications) et le verrouillage (activer/désactiver), déplacés hors du Journal. Le Journal ne garde que la liste des jours et « Mes données ». Bouton retour vers l'onglet précédent. Le texte « Tout reste sur cet appareil » est masqué sous 440 px pour garder le nom sur une ligne.

- 2026-12-18 (point du soir) :
  - Carte facultative « Point du soir » sur l'écran Jour (repliée par défaut, bouton « Ajouter un point du soir », ouverte d'office si le soir est déjà renseigné). Elle reprend les questions suivies sauf le sommeil, affiche « Ce matin : … » sous chaque question et propose un champ « Qu'est-ce qui a changé ? » (200 caractères). Les réponses du matin ne sont jamais écrasées.
  - Modèle : `entry.ev = { <indicateur>: 1-5, n: "texte" }` à côté des réponses du matin (`entry.<indicateur>`). Valeur d'un jour pour les courbes, le calendrier et les tendances = moyenne matin/soir quand les deux existent ; la météo de l'accueil suit la dernière réponse du jour. Infobulle des courbes : « Matin / Soir ».
  - Journal : « Calme → Tendu » quand les deux moments diffèrent et ligne « Ce qui a changé le soir ». PDF psy : « (matin), puis … (soir) » et l'événement noté le soir. La carte de soutien (idées sombres) s'applique aussi aux réponses du soir.

- 2026-12-18 (calendrier matin/soir) : dans le calendrier du mois, le matin et le soir sont deux données distinctes, sans moyenne : un jour renseigné aux deux moments est coupé en deux (moitié gauche = matin, moitié droite = soir), un jour avec le seul matin est coloré en entier, un jour avec le seul soir a sa moitié gauche vierge. Les courbes de tendance gardent la moyenne glissante matin/soir.

- 2026-12-18 (courbes matin/soir) : sur les courbes de tendance, matin et soir sont deux points distincts par jour (point plein = matin, cercle = soir, légèrement décalés quand les deux existent). La moyenne glissante 7 jours, la moyenne de la période et l'écart avec la période précédente comptent chaque point comme une donnée (matin et soir séparés). Même lecture dans le PDF. Le sommeil reste un point par jour.

- 2026-12-18 (graphes) : la sélection de texte est désactivée sur les graphes (`user-select: none`, pas de menu contextuel de sélection au toucher long), pour que glisser le doigt ou la souris serve uniquement à lire les infobulles.

- 2026-12-18 (axe matin/soir) : l'axe horizontal des courbes a deux créneaux par jour (matin puis soir) : le point plein est placé au créneau « matin » et le cercle au créneau « soir », côte à côte. Étiquettes de date centrées sur le jour (toutes les dates jusqu'à 14 jours, avec « matin » / « soir » sous chaque créneau à 7 jours), séparateurs de jours discrets jusqu'à 31 jours. L'infobulle et le trait de repérage suivent le créneau touché (« 18 déc. soir » + réponse de ce moment). La moyenne glissante reste tracée au centre de chaque jour. Le sommeil est placé au créneau du matin.

- 2026-12-18 (trait continu matin/soir) : la moyenne glissante 7 jours est calculée et tracée à chaque créneau (matin, puis soir) et non plus une fois par jour : le trait épais passe donc par les deux points de chaque jour, sans interruption. Le repère de fin et la valeur « Moyenne 7 j » de l'infobulle suivent le créneau touché.

- 2026-12-18 (médiane) : la moyenne est remplacée par la médiane partout où l'app résume des données : trait épais des courbes (médiane glissante 7 jours par créneau matin/soir), valeur de la période sur chaque graphe (« méd. ») et écart avec la période précédente, infobulle (« Médiane 7 j »), tableau de synthèse du PDF (« Médiane »), phrase de tendance sommeil. Chaque point (matin, soir) compte pour une donnée. Les graduations restent à 0,5 près, la médiane de valeurs de 1 à 5 étant un entier ou un demi-entier.

- 2026-12-18 (deux courbes) : chaque graphe affiche deux courbes : une ligne fine point à point qui relie les réponses consécutives dans l'ordre (matin, soir, matin suivant…, coupée après plus d'un jour sans réponse) pour lire le jour le jour, et le trait épais de la médiane glissante 7 jours. Légende mise à jour sous le sélecteur de période et dans le PDF.

- 2026-12-18 (épaisseurs inversées) : la courbe point à point (jour le jour) est maintenant le trait épais, la médiane glissante 7 jours est la ligne fine. Les points du matin sont pleins et cernés de blanc pour rester lisibles sur le trait. Légendes (écran et PDF) mises à jour.
