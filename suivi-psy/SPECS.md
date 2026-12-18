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
