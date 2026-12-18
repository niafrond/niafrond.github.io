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
