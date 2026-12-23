# remote-launcher — relancer les sessions Claude depuis le téléphone

Service web local (Node sans dépendance) qui pilote les sessions `claude --remote-control "PC <projet>"`
des projets `mon-materiel`, `mon-local`, `mon-traiteur` et `niafrond.github.io` (une session tmux chacune :
`mon-materiel`, `mon-local`, `mon-traiteur`, `niafrond_github_io`).

- **Page** (`index.html`) : une carte par projet (voyant en cours/arrêtée, 12 dernières lignes du terminal),
  boutons Démarrer / Relancer / Arrêter. Rafraîchie toutes les 15 s.
- **API** (`server.mjs`, port **8765**, `0.0.0.0`) : `GET /api/etat`, `POST /api/<projet>/(start|restart|stop)`.
  Liste blanche de projets ; actions exécutées par `session.sh`.
- **Accès** : jeton secret dans `~/.config/claude-launcher/token` (WSL, hors dépôt). Première visite :
  `http://<IP du PC>:8765/?t=<jeton>` (à mettre en favori) → cookie d'un an. Sans jeton : 401.
- **Toujours actif** : `start-claude-remote.vbs` (dossier Démarrage Windows) → `dev/start-claude-remote.sh`
  → `session.sh service` (session tmux `launcher`, boucle de relance) + une session par projet.
- **Réseau local** : WSL2 est en NAT. La tâche planifiée `ClaudeLauncherLan` (droits admin, ouverture de
  session ; installée par `install-windows.ps1`, exécute `lan-forward.ps1`) ouvre le pare-feu pour le
  sous-réseau local, redirige `0.0.0.0:8765` vers l'IP WSL (`netsh portproxy`, remise à jour si l'IP change)
  et relance le service s'il est tombé.
- HTTP en clair : réservé au réseau local de confiance.
