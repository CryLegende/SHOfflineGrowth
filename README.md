<div align="center">

<img src="assets/logo.png" alt="SkyHand" width="140">

# SHOfflineGrowth

*Les plantes et les bébés animaux continuent de pousser quand leur île est déchargée : le temps passé est rattrapé au retour.*

<img src="https://img.shields.io/badge/Paper-26.3-f2a900?style=for-the-badge" alt="Paper 26.3"> <img src="https://img.shields.io/badge/Java-25-e76f00?style=for-the-badge" alt="Java 25"> <img src="https://img.shields.io/badge/SkyHand-Opale-3aa655?style=for-the-badge" alt="SkyHand Opale">

</div>

---

## Présentation

Quand plus personne n'est autour d'une île, ses chunks se déchargent et plus rien n'y pousse. SHOfflineGrowth note l'heure du déchargement dans le chunk lui-même. Au retour d'un joueur, les plantes et les animaux poussent d'un coup selon le temps passé.

- Cultures, cannes à sucre, cactus, bambous, lianes, algues, tiges de pastèque et de citrouille avec leurs fruits, pousses d'arbres. Chaque plante a sa durée de pousse complète dans `config.yml`.
- Bébés animaux, attente avant de se reproduire, laine des moutons tondus. Un animal bloqué dans son âge ou sans intelligence (PNJ, décoration) n'est jamais touché.
- La pousse passe par les événements du jeu : une protection ou un réglage d'île peut l'empêcher, et le niveau d'île compte les nouveaux blocs comme pour une pousse normale.
- Rien n'est chargé au démarrage et aucune base n'est tenue à jour. Un chunk suivi porte deux petites valeurs dans ses propres données, un animal une seule. Une île supprimée ou recréée repart de zéro toute seule.
- Les plantes d'un chunk rechargé sont cherchées hors du fil du serveur, puis poussent quelques-unes par tick, dans une limite de temps réglable. Une grosse ferme pousse en quelques ticks sans ralentir le serveur.
- Compatible avec les mondes qui tournent sur plusieurs fils : la pousse se fait entre deux ticks de mondes, jamais en même temps qu'eux.
- Un chunk attend que ses huit voisins soient chargés avant de pousser : un arbre ou un fruit qui déborde ne fait jamais charger un chunk de force, et un chunk au bord de la vue ne coûte rien tant qu'il ne peut pas pousser.
- Les cultures à stades et les pousses d'arbre viennent des listes du jeu : celles d'une prochaine version se règlent dans `config.yml` sans changer le code.

Utilisé sur : **Opale**.

## Dépendances

Aucune.

## Commandes

| Commande | Alias | Description | Permission |
|---|---|---|---|
| `/shofflinegrowth status` | | Le rattrapage en cours, ce qui a poussé depuis le démarrage et le temps de calcul par tick. | `shofflinegrowth.admin.status` |
| `/shofflinegrowth chunk` | | Les plantes du chunk où l'on se trouve, combien peuvent encore pousser, et si le chunk est suivi. | `shofflinegrowth.admin.chunk` |
| `/shofflinegrowth reload` | | Recharge `config.yml` et `messages.yml`. Un fichier illisible ne change rien : le message donne le fichier et l'erreur. | `shofflinegrowth.admin.reload` |

`status` et `reload` marchent aussi depuis la console. Sans argument, la commande rappelle les formes que l'on a le droit d'utiliser.

## Permissions

| Permission | Description | Par défaut |
|---|---|---|
| `shofflinegrowth.admin` | Toute l'administration (parent des trois permissions suivantes). | `op` |
| `shofflinegrowth.admin.status` | `/shofflinegrowth status`. | `op` |
| `shofflinegrowth.admin.chunk` | `/shofflinegrowth chunk`. | `op` |
| `shofflinegrowth.admin.reload` | `/shofflinegrowth reload`. | `op` |

## Configuration

Fichiers par défaut, avec des valeurs d'exemple. Cliquez sur un fichier pour l'ouvrir :

<pre>
plugins/SHOfflineGrowth/
├── <a href="src/main/resources/config.yml">config.yml</a>     mondes, durées des plantes et des animaux, arbres, limite de calcul
└── <a href="src/main/resources/messages.yml">messages.yml</a>   messages du plugin
</pre>

Un fichier `reprise.txt` peut être posé à côté avant le premier démarrage : une ligne `monde x z heure` par chunk quitté avant l'installation, l'heure étant celle de son départ en millisecondes. Chaque chunk listé est rattrapé à son prochain chargement, puis le fichier disparaît quand tous ont été revus.

## Compilation

Java 25 et Maven :

```bash
mvn clean package
```

Le jar est généré dans `target/`.

---

<div align="center">

<sub>Développé par <b>Cry_Legende</b> pour le serveur <b>SkyHand</b> · Tous droits réservés</sub>

</div>
