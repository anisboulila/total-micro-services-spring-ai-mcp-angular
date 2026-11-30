# Proposal

## Why

Le backlog global prévoit comme premier jalon agentique une utilisation de Spring AI sans outil métier. Le vertical slice Customer étant terminé et ses contrats canoniques consolidés, ce jalon doit maintenant isoler Spring AI, la configuration d’un modèle local et `ChatClient` avant d’introduire Tool Calling, MCP ou toute donnée applicative.

Cette change transforme le jalon global 7.1 et la première étape pédagogique de `introduce-agentic-profile-lookup` en une petite tranche exécutable, compréhensible et testable. Elle ne crée aucun besoin métier supplémentaire et ne redéfinit ni US-03, US-08 ni US-09.

## What Changes

- Ajouter un module `assistant-service` minimal au reactor Maven pour expérimenter Spring AI sans dépendre de Customer ou de la Gateway.
- Intégrer Spring AI avec une dépendance locale configurée séparément du code, conformément à DEC-15 et à la décision de principe TD-11 en faveur d’un modèle local.
- Construire le premier parcours synchrone `message utilisateur → prompt système → ChatClient → réponse texte`.
- Exposer ce parcours uniquement dans un contexte local ou de test pendant ce jalon ; aucune route Gateway publique n’est ajoutée.
- Définir une API d’entrée et une sortie simples, avec validation de la taille du message et erreurs contrôlées lorsque le modèle est indisponible ou invalide.
- Utiliser des doubles déterministes pour tester sans rendre la CI dépendante d’un serveur de modèle externe.
- Documenter chaque étape afin de pouvoir expliquer le rôle de Spring AI, du modèle, du prompt et de `ChatClient`.

## Capabilities

### New Capabilities

- `basic-local-chat`: échange conversationnel synchrone sans outils, mémoire métier ni données applicatives, soutenu par Spring AI `ChatClient` et un modèle local configurable.

### Modified Capabilities

Aucune. Cette change ne modifie ni les parcours Customer canoniques, ni les contrats API, ni US-08/US-09.

## Impact

- Ajoute le module prévu `assistant-service` et les dépendances Spring AI nécessaires lors de l’implémentation.
- Ajoute la configuration d’un fournisseur local ; Ollama est le défaut architectural décidé, mais son modèle/version exacts, l’endpoint et les limites concrètes restent à arrêter avant application.
- Ne nécessite ni PostgreSQL Customer, ni Keycloak, ni Gateway, ni MCP, ni Tool Calling pour ses tests unitaires.
- Une vérification locale avec modèle réel restera optionnelle et distincte de la suite déterministe.
- Ne réalise aucun historique, RAG, Agent autonome, streaming SSE, accès Customer/Account, écriture métier, canal UI ou exposition publique.
- Les tâches globales 7.1 et la première section de `introduce-agentic-profile-lookup` sont satisfaites par cette change détaillée; les plans existants ne sont pas modifiés.