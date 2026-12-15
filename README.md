# FastFood Manager — Android

Application Android Kotlin + Jetpack Compose, avec stockage local SQLite pour permettre les opérations de base hors connexion.

## État réel de cette livraison

Cette archive contient une première version exécutable orientée caisse et suivi opérationnel :
- Tableau de bord du jour (CA, dépenses, commandes, coût des marchandises vendues, marge brute, unités et valeur du stock).
- Catalogue : création de produits et coûts unitaires.
- Ventes unitaires : validation transactionnelle et déduction du stock.
- Ajustements rapides de stock avec journal des mouvements.
- Saisie et historique des dépenses.
- Graphique des ventes par produit alimenté par les ventes locales réelles.
- Base locale persistante SQLite.

**Modules non encore implémentés dans cette version :** authentification et rôles réels, recettes multi-ingrédients, achats/fournisseurs, remboursements et annulations, caisse avec clôture, synchronisation Supabase, multi-établissements, KDS, livraison, tables/réservations, exports PDF/Excel et prévisions avancées. Le schéma Supabase fourni est un socle initial et n'est pas encore connecté à l'application. Ne pas utiliser cette version comme logiciel comptable certifié.

## Prérequis
- Android Studio récent ou environnement CI.
- JDK 17.
- Android SDK 35.
- Gradle 8.9 (le workflow GitHub Actions l'installe).

## Compiler localement
Depuis la racine du projet :
```bash
gradle testDebugUnitTest --stacktrace
gradle assembleDebug --stacktrace
```
APK attendu : `app/build/outputs/apk/debug/app-debug.apk`.

## Compiler avec GitHub Actions
1. Créer un dépôt GitHub.
2. Envoyer le contenu de cette archive à la racine du dépôt.
3. Ouvrir l'onglet **Actions**.
4. Lancer le workflow **Android CI** ou pousser un commit sur `main`.
5. Télécharger l'artefact `fastfood-manager-debug-apk`.

## Supabase
Le fichier `supabase/migrations/0001_initial_schema.sql` fournit un schéma initial et des politiques RLS de base. Pour l'activer :
1. Créer un projet Supabase.
2. Exécuter le SQL dans SQL Editor.
3. Vérifier et compléter les politiques avant d'y stocker des données de production.
4. Une intégration Android (URL, clé anon, authentification, synchronisation et gestion des conflits) reste à développer. Ne jamais placer la clé `service_role` dans l'application.

## Vérification
Cette archive a été corrigée par relecture du code ; elle n'a **pas pu être compilée ni testée** dans l'environnement de correction (pas de SDK Android). La compilation et les tests réels sont faits par le workflow GitHub Actions : s'il échoue, envoyer le journal d'erreur pour correction.

## Données
Au premier lancement, quatre produits d'exemple sont insérés pour permettre de tester la caisse. Ils sont des données de démonstration, pas des données commerciales réelles. Les ventes et dépenses créées ensuite sont conservées sur l'appareil.
