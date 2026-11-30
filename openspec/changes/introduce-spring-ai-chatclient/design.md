# Design

## Context

DEC-15 retient Spring AI `ChatClient` et un modèle local par défaut. TD-11 exige encore de fixer le modèle/version, le transport, le prompt, les timeouts et les tests déterministes. Le backlog global rattache ce jalon à 7.1, tandis que `introduce-agentic-profile-lookup` le décrit comme première étape avant Tool Calling. Aucune implémentation Spring AI n’existe aujourd’hui dans le reactor Maven.

Cette change réalise uniquement ce premier palier. Voir `proposal.md` pour sa motivation et `specs/basic-local-chat/spec.md` pour son contrat observable.

## Goals / Non-Goals

**Goals:**

- rendre visible le chemin entre message, prompt, modèle et réponse ;
- apprendre la configuration Spring AI avec le minimum de couches ;
- obtenir un service testable sans serveur LLM obligatoire ;
- démontrer le fournisseur local Ollama dans une vérification locale séparée ;
- laisser le fournisseur remplaçable par configuration plutôt que par refactorisation ;
- produire une base réutilisable par le futur Tool Calling.

**Non-Goals:**

- Tool Calling, callbacks ou allow-list d’outils ;
- MCP, serveurs MCP ou accès REST Customer/Account ;
- historique, mémoire, RAG, Agent autonome ou multi-agents ;
- streaming SSE, interface Angular, route Gateway publique ou sécurité OIDC applicative ;
- métriques de coût, évaluation statistique ou observabilité distribuée ;
- cache de réponse, retry automatique ou logique de résilience avancée.

## Decisions

### Décision 1 — Un module isolé `assistant-service`

Le jalon ajoute un module Maven séparé plutôt que de mélanger Spring AI avec `customer-service` ou la Gateway.

**Rationale :** Spring AI introduit des dépendances et un cycle de vie distincts du domaine Customer. Le module isolé permet de le comprendre, tester et retirer sans toucher les parcours métier.

**Alternatives :**

- Spring AI dans Customer : rejeté car il couple IA et données métier dès la première étape.
- Prototype hors reactor : rejeté car il ne validerait ni les conventions Maven ni une intégration future reproductible.

### Décision 2 — Flux synchrone et linéaire

```text
request text
    |
    v
validation
    |
    v
ChatClient
    | system prompt
    | user message
    v
ChatModel local
    |
    v
text response
```

Aucun streaming n’est introduit. Une demande produit au plus un appel modèle et renvoie une réponse complète.

**Rationale :** le flux synchrone rend chaque étape observable dans un test ou un debugger. Le SSE ajoute une autre API, des erreurs différées et un cycle d’annulation qui ne sont pas nécessaires pour comprendre `ChatClient`.

### Décision 3 — Spring AI comme façade, Ollama comme fournisseur local par défaut

La logique applicative dépend de `ChatClient`/`ChatModel`, pas d’un client HTTP Ollama. Les propriétés de base URL, modèle et timeout restent configurables. Ollama respecte le défaut DEC-15, mais le modèle/version exact n’est pas inventé : il doit être vérifié avec l’installation locale avant l’application.

**Alternatives :**

- fournisseur distant : rejeté pour ce jalon à cause des secrets, du coût et de l’envoi de messages hors de l’environnement local ;
- client Ollama direct : rejeté car il contournerait l’apprentissage de l’abstraction Spring AI.

### Décision 4 — Tests doubles avant test avec modèle réel

Le comportement est validé avec un double `ChatModel` ou une configuration de test équivalente. Le test vérifie explicitement le prompt système, le message utilisateur, le nombre d’appels et les résultats nominal/erreur. Le serveur Ollama n’est pas requis pour la suite standard.

Un test ou script manuel local optionnel valide séparément la connectivité avec le modèle retenu. Son résultat ne remplace pas les tests déterministes.

### Décision 5 — API minimale et endpoint non public

Le service expose une forme simple : entrée `{ "message": "..." }`, sortie texte ou structure minimale. Le choix exact de transport local et du chemin HTTP peut rester technique tant qu’il n’ajoute pas de route Gateway.

La validation rejette message absent, vide ou trop long avant l’appel. Le timeout est configuré et l’échec est traduit sans exposer URL interne, exception ou secret. Il n’y a aucun retry automatique dans ce jalon.

### Décision 6 — Une classe par responsabilité, sans infrastructure prématurée

Le minimum envisagé est :

- une configuration Spring AI/Ollama ;
- un contrôleur ou point d’entrée local très fin ;
- un service de chat lisible ;
- un modèle d’erreur/API simple ;
- des tests unitaires ou de tranche ciblés.

Les interfaces génériques, ports/adapters, orchestrateurs, caches et couches de persistance sont exclus tant qu’ils ne répondent pas à un besoin observable.

### Décision 7 — Ce change est un sous-jalon, pas une duplication du backlog

Cette change détaille uniquement les tâches du jalon global 7.1 et la section 1 de `introduce-agentic-profile-lookup`. Les tâches futures de Tool Calling, MCP, sécurité Customer, US-08 et US-09 restent dans leurs changes existantes. Le backlog global conserve une seule référence de dépendance, sans recopier les tâches de cette change.

## Progression pédagogique attendue

| Étape | Concept appris | Résultat observable |
|---|---|---|
| 1 | module Maven et dépendance Spring AI | module compile seul dans le reactor |
| 2 | auto-configuration du fournisseur | configuration chargée, sans appel modèle dans les tests |
| 3 | `ChatClient` et prompt système | appel simulé avec messages vérifiables |
| 4 | entrée/sortie minimale | message valide produit une réponse texte |
| 5 | erreurs et timeout | échec contrôlé, sans retry ni détail technique |
| 6 | modèle local réel | une démonstration locale distincte de la CI |
| 7 | documentation et clôture du jalon | code explicable ligne par ligne et limites connues |

## Risks / Trade-offs

- [Version Spring AI incompatible avec Spring Boot] → verrouiller une version/BOM compatible au début du plan, avant le code applicatif.
- [Tests dépendants d’Ollama] → doubles déterministes dans la suite standard ; test réel séparé et optionnel.
- [Exposition publique accidentelle] → aucune route Gateway et profil local seulement ; vérifier les routes disponibles.
- [Réponse non déterministe utilisée comme assertion] → tests sur structure, appel et traduction d’erreur, pas sur la prose exacte d’un LLM réel.
- [Couche plus grande que nécessaire] → chaque tâche doit introduire un seul concept et rester réversible.
- [Logs contenant le message utilisateur] → ne pas journaliser le contenu par défaut ; observer seulement présence/absence, résultat technique et durée.

## Migration Plan

1. Ajouter le module et verrouiller les versions sans aucun endpoint.
2. Ajouter la configuration du fournisseur et vérifier son chargement.
3. Ajouter le service `ChatClient` avec modèle simulé.
4. Ajouter entrée, validation, sortie et traduction d’erreurs.
5. Ajouter une vérification locale Ollama documentée sans rendre les tests dépendants du serveur.
6. Ne rien changer dans Customer ou Gateway ; rollback limité à retirer le module/configuration du reactor si le jalon est abandonné.

## Open Questions

- Quelle version Spring AI compatible avec Spring Boot 3.5.10 est retenue ?
- Quel modèle Ollama et quel tag de version sont disponibles et assez petits pour la démonstration locale ?
- Quelle limite de longueur de message est raisonnable pour ce premier test ?
- Quel format d’erreur suit les conventions existantes sans ajouter une couche de gestion d’erreur disproportionnée ?

Ces points n’exigent pas de changement de périmètre. Ils doivent être arrêtés dans les premières tâches de vérification ou de configuration, avant l’application des tâches qui en dépendent.