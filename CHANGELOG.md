# Changelog

## 1.0.1 — corrections
- Vente : le stock, le prix et le coût sont maintenant relus dans la transaction SQLite (plus de vente enregistrée sans déduction de stock en cas de double appui ou de stock modifié entre-temps).
- Ajustement de stock : le journal enregistre la variation réellement appliquée (le stock ne descend plus sous zéro avec un journal faussé).
- Écran Ventes : le message « Vente enregistrée » n'apparaît que si la vente a réellement été validée.
- Format des montants : séparateur de milliers fiable (« 1 234 567 FCFA »).
- Tableau de bord : ajout du coût des marchandises vendues, de la marge brute et de la valeur du stock (au coût), calculés sur les données réelles.
- Règles de calcul extraites dans `Finance.kt` et couvertes par de vrais tests unitaires.
- Validation des saisies côté base (produit, dépense).
- Supabase : migration `0002_indexes.sql` (index de performance).
- Workflow CI : `--stacktrace` pour des erreurs lisibles.

## 1.0.0 — première base fonctionnelle
- Persistance locale SQLite.
- Produits, ventes simples, dépenses et mouvements de stock.
- Dashboard avec indicateurs du jour.
- Graphique réel des ventes par produit.
- Workflow CI Android.
- Schéma SQL Supabase initial et RLS de base.
