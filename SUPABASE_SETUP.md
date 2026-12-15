# Configuration Supabase

1. Créer un projet Supabase.
2. Ouvrir SQL Editor.
3. Exécuter `supabase/migrations/0001_initial_schema.sql`, puis `0002_indexes.sql`.
4. Créer un utilisateur depuis Authentication.
5. Créer une organisation et un établissement, puis associer le profil de l'utilisateur à l'organisation.
6. Tester les politiques RLS avec plusieurs comptes.

Important :
- Le client Android livré n'effectue pas encore de synchronisation Supabase.
- Le schéma fourni est une base de départ à auditer avant production.
- Ne jamais intégrer `service_role` dans l'APK.
