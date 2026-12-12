# 🍄 StandStock

Caisse et gestion de stock **100 % hors ligne** pour tablette Android, pensée pour les stands de créateurs
(miniatures, boules de Noël, aimants…), avec encaissement carte via un **terminal SumUp**.

## Ce que fait l'application

| Onglet | Rôle |
|---|---|
| **Caisse** | Bouton **Scanner** : on présente les étiquettes QR devant la caméra, chaque scan ajoute l'article au panier (bip). Grille d'articles avec photos, filtres par catégorie, recherche, panier, remise (€ ou %), « montant libre ». Paiement **carte (SumUp)**, **espèces** (avec calcul du rendu monnaie) ou **autre**. |
| **Articles** | **Étiquettes QR** (planches A4 à imprimer, voir plus bas). Fiches produit (photo, prix, coût de revient, stock, seuil d'alerte, catégorie, référence), réassort rapide +/−, filtres « stock bas / épuisés / masqués », gestion des catégories (emoji + couleur). |
| **Ventes** | Historique groupé par jour, détail d'une vente, annulation (remise en stock), export **CSV** pour la compta. |
| **Bilan** | Chiffre d'affaires, nombre de ventes, panier moyen, articles vendus, marge estimée, courbe par heure/jour/mois, meilleures ventes, répartition par catégorie et moyen de paiement, stock à surveiller. Filtrable par période **et par marché**. |
| **Réglages** | Marché en cours (les ventes y sont rattachées), connexion SumUp + appairage du terminal + mode démo, **sauvegarde / restauration** (.zip avec photos), import de catalogue JSON. |

### Règle d'or du stock
Pour un paiement carte, le panier est envoyé au terminal SumUp ; **le stock n'est décrémenté que si SumUp confirme le paiement**.
- Paiement refusé / annulé → le panier est conservé, rien n'est enregistré.
- Statut inconnu (réseau perdu) → l'app demande de vérifier dans l'app SumUp avant de valider.
- Si Android ferme l'app pendant le paiement, le panier est retrouvé au redémarrage.
- Chaque paiement a un identifiant unique (`foreignTransactionId`) : une vente ne peut pas être comptée deux fois.

## Installer l'APK (sans Android Studio)

Chaque push sur `main` déclenche GitHub Actions (`.github/workflows/android.yml`) qui compile l'APK signé
et le publie dans **Releases**. Sur la tablette : télécharger `StandStock-1.0.N.apk` → l'ouvrir →
autoriser « Installer des applis inconnues » pour le navigateur / gestionnaire de fichiers → Installer.
Les versions suivantes s'installent **par-dessus** (données conservées) tant qu'elles sont signées avec la même clé.

La clé de signature n'est **pas** dans le dépôt : elle est dans les secrets GitHub
(`STANDSTOCK_KEYSTORE_B64`, `STANDSTOCK_STORE_PASSWORD`, `STANDSTOCK_KEY_ALIAS`, `STANDSTOCK_KEY_PASSWORD`)
et une copie locale doit être gardée en lieu sûr. Sans ces secrets, le workflow signe avec une clé de debug.

## Compiler et installer

1. Ouvrir le dossier dans **Android Studio** (version récente, compatible AGP 9).
   > Le projet n'a pas pu être compilé dans l'environnement où il a été généré (pas d'accès aux dépôts Maven).
   > Si Android Studio propose une mise à jour d'AGP / Gradle ou signale une petite erreur d'import, accepter ses corrections.
   > Le fichier `gradle-wrapper.jar` n'est pas inclus : Android Studio le régénère (ou `gradle wrapper` en ligne de commande).
2. Laisser Gradle synchroniser (le SDK SumUp vient de `https://maven.sumup.com/releases`).
3. Brancher la tablette en mode développeur → **Run ▶**, ou *Build → Generate Signed APK* pour un APK à installer.

### Versions (alignées sur les prérequis du SDK SumUp 7.x)
AGP 9.2.1 · Kotlin 2.4.0 · Java 17 · minSdk 26 · targetSdk 36 · `com.sumup:merchant-sdk:7.2.0`

Tout le code SumUp est isolé dans `app/src/main/java/fr/standstock/payment/SumUpGateway.kt`.
Si une version du SDK déplace une classe, seuls les imports de ce fichier sont à ajuster
(référence : <https://github.com/sumup/sumup-android-sdk>).

## Tarifs salon / marché

Chaque article (et chaque gamme de prix) a un **prix salon / convention** et, facultativement, un **prix marché**.
Chaque événement est de type *Salon / convention* ou *Marché* : la caisse applique automatiquement le bon tarif
(pastille « Tarif Marché » à côté du nom de l'événement). *Réglages → Tarif marché* calcule tous les prix marché d'un coup
(prix salon − X %, arrondi à l'euro). Les QR codes ne contiennent **jamais** le prix : une seule étiquette pour les deux tarifs,
imprimable sans prix, avec le prix salon, le prix marché ou les deux.

## Rapport des ventes (PDF A4 paysage)

Chaque marché / salon a une **date de début et une durée** (1 à 60 jours). Dans *Ventes*, choisir le marché puis
**Rapport PDF** : page 1 = récapitulatif **jour par jour** sur toute la durée (carte bancaire / espèces / autre / remises / total,
y compris les jours sans vente), puis une page de détail par journée avec sous-total. Impression directe en A4 paysage ou envoi.
Le CSV contient aussi un récapitulatif par jour.

## Tri des articles

En caisse, les articles sont triés par **prix croissant** par défaut (les petites pièces, qui partent le plus, en premier).
Autres tris : prix décroissant, nom, plus vendus, stock le plus bas (mémorisé, réglable aussi dans *Articles*).

## Reçus, factures et certificats

Après un encaissement (« Envoyer un reçu ») ou depuis *Ventes → détail → Reçu PDF* : reçu ou facture A4
(coordonnées de *Réglages → Ma boutique*, mention « TVA non applicable, art. 293 B du CGI » modifiable),
avec en option un **certificat d'authenticité** par pièce (photo, description, texte personnalisable, signature).
Le PDF part via le menu de partage Android : e-mail, SMS/MMS, WhatsApp, Drive, impression…
Le numéro de pièce est `année-n° de vente`. À vérifier selon le statut de l'activité (mentions obligatoires d'une facture).

## Étiquettes QR et scan

*Articles → Étiquettes QR* :
- **Articles** : une étiquette par article (bouton « 1 par pièce en stock » pour étiqueter tout le stock d'un coup). Le stock est décrémenté à la vente.
- **Gammes de prix** : un QR générique (ex. « Aimant 5 € ») pour les petites pièces au même prix, sans fiche individuelle.
  Pas de suivi de stock, mais la catégorie choisie alimente le bilan.
- 3 formats sur A4 : 40, 24 ou 12 étiquettes par page, avec traits de découpe, aperçu à l'écran,
  puis **Imprimer / PDF** (dialogue d'impression Android : imprimante Wi‑Fi ou « Enregistrer au format PDF »).

En caisse, **Scanner** ouvre la caméra en scan continu (bascule caméra avant / arrière, choix mémorisé).
Un même code n'est compté qu'une fois toutes les 1,5 s ; on rescane pour ajouter un 2ᵉ exemplaire.
Les codes-barres classiques (EAN‑13/8, Code 128, UPC) sont aussi reconnus s'ils correspondent à la **référence** d'un article.

Format des QR (`data/QrPayload.kt`) : `SS1:P:<id>` pour un article, `SS1:T:<id>` pour une gamme (l'ancien format à prix fixe `SS1:PRICE:…` reste reconnu).
Le contenu scanné est traité comme non fiable (parsing strict, montants bornés).
⚠️ Les QR d'articles reposent sur l'identifiant interne : ils restent valables après une sauvegarde/restauration,
mais pas si le catalogue est recréé de zéro sur une autre tablette (il faudrait alors réimprimer).

Bibliothèques : ZXing (`com.google.zxing:core` pour générer, `zxing-android-embedded` pour scanner), sans Google Play Services ni réseau.

## Mettre en route SumUp

1. Sur **me.sumup.com** (compte de ta mère) → *Paramètres développeur* → créer une **clé affiliée** en indiquant
   l'identifiant d'application **`fr.standstock`** (doit correspondre à `applicationId`).
2. Dans l'app : **Réglages → Paiement carte** → coller la clé → **Se connecter** (identifiants SumUp).
3. **Terminal** → appairer le lecteur en Bluetooth (Solo, Solo Lite, Air…).
4. Désactiver le **mode démo** (activé par défaut pour s'entraîner sans terminal).

Astuce : le bouton « Réveiller » (ou simplement l'ajout d'un article au panier) appelle `prepareForCheckout()`
pour que le terminal soit prêt quand le client paie. Minimum SumUp : 1,00 €.

Remboursements : ils se font dans l'app SumUp. « Annuler la vente » dans StandStock remet uniquement les articles en stock.

## Données et sauvegarde

- Base **SQLite** locale (`standstock.db`), photos dans le stockage privé de l'app. Aucun serveur.
- `allowBackup=false` : la sauvegarde est **explicite** → *Réglages → Sauvegarder* produit un `.zip`
  (`standstock.json` + `images/`) à mettre sur Drive, clé USB, mail…
- *Restaurer* remplace toutes les données (protection contre les chemins malveillants dans le zip).

## Plus tard : synchro avec le site web

`data/CatalogImport.kt` définit une interface `CatalogSource` :
- aujourd'hui `JsonFileCatalogSource` (fichier JSON, cf. `docs/exemple-catalogue.json`) ;
- demain une implémentation HTTP (export JSON du site, API WooCommerce/Shopify…) branchée sur le même `CatalogImporter.merge()`.

La fusion se fait par `id_externe`, puis `reference`, puis nom ; le stock de la tablette n'est écrasé que si on le demande.
Le champ `external_id` existe déjà dans la table `products` pour faire le lien avec le site.

## Structure

```
app/src/main/java/fr/standstock/
├── StandStockApp.kt / MainActivity.kt   (init, retour des résultats SumUp)
├── payment/SumUpGateway.kt              (seule dépendance au SDK SumUp)
├── print/                               (rendu des planches d'étiquettes, impression PDF)
├── data/                                (SQLite, ventes, stats, sauvegarde, CSV, import)
└── ui/                                  (thème « forêt enchantée », écrans Compose)
```
