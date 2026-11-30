# Basic Local Chat Specification

## Purpose

Définir le premier échange conversationnel local sans outil, accès métier, mémoire persistante ni fournisseur distant, afin d’établir le socle observable de Spring AI `ChatClient`.

## Requirements

### Requirement: Échange conversationnel synchrone sans outil
The system MUST accept a text message, send it through one local chat model invocation, and return the resulting text without exposing tools or application data to the model.

#### Scenario: Réponse normale
- **GIVEN** le fournisseur local est disponible
- **WHEN** un utilisateur envoie un message texte valide
- **THEN** le système exécute une requête de chat synchrone
- **AND** retourne une réponse texte non vide
- **AND** aucun outil, fichier, base ou service métier n’est exposé pendant cet échange

#### Scenario: Aucun contexte conversationnel persistant
- **GIVEN** deux demandes indépendantes sont envoyées
- **WHEN** chaque demande est traitée
- **THEN** la seconde ne reçoit pas implicitement les messages ou résultats de la première
- **AND** aucune conversation n’est persistée

### Requirement: Prompt système minimal et vérifiable
The system MUST apply one versioned system prompt to each chat request while keeping the user message distinct from system instructions.

#### Scenario: Prompt appliqué
- **GIVEN** un prompt système configuré
- **WHEN** une demande utilisateur valide est reçue
- **THEN** le modèle reçoit le prompt système avant le message utilisateur
- **AND** le message utilisateur ne remplace pas les instructions système

#### Scenario: Changement de prompt explicite
- **GIVEN** une nouvelle version de prompt est fournie par configuration ou par code versionné
- **WHEN** l’application démarre
- **THEN** la version active est identifiable dans la configuration ou la documentation technique
- **AND** aucune valeur de prompt n’est déduite d’un secret ou d’une donnée utilisateur

### Requirement: Entrée utilisateur bornée et validée
The system MUST reject missing, blank or oversized user messages before invoking the model.

#### Scenario: Message valide
- **GIVEN** un message non vide respectant la limite configurée
- **WHEN** la demande est validée
- **THEN** le fournisseur de modèle est appelé une fois

#### Scenario: Message manquant ou vide
- **GIVEN** un message absent, vide ou composé uniquement d’espaces
- **WHEN** la demande est validée
- **THEN** le système retourne une erreur client contrôlée
- **AND** le fournisseur de modèle n’est pas appelé

#### Scenario: Message trop long
- **GIVEN** un message dépassant la limite configurée
- **WHEN** la demande est validée
- **THEN** le système retourne une erreur client contrôlée
- **AND** le fournisseur de modèle n’est pas appelé

### Requirement: Réponse du modèle contrôlée
The system MUST return a controlled error when the local model is unavailable, exceeds its timeout, or provides an unusable response.

#### Scenario: Modèle indisponible
- **GIVEN** le fournisseur local n’est pas joignable
- **WHEN** une demande valide est traitée
- **THEN** le système retourne une erreur contrôlée d’indisponibilité
- **AND** elle n’expose ni URL interne, ni exception technique, ni secret

#### Scenario: Timeout du modèle
- **GIVEN** le fournisseur local dépasse le délai configuré
- **WHEN** la demande expire
- **THEN** le système arrête cette tentative
- **AND** retourne une erreur contrôlée sans retry automatique

#### Scenario: Réponse vide ou invalide
- **GIVEN** le fournisseur répond sans texte exploitable
- **WHEN** la réponse est interprétée
- **THEN** le système n’invente pas de contenu
- **AND** retourne une erreur contrôlée

### Requirement: Tests déterministes du parcours de chat
The system MUST provide deterministic automated tests that do not require a running external or local model server.

#### Scenario: Flux nominal simulé
- **GIVEN** un fournisseur de test retourne une réponse connue
- **WHEN** le parcours de chat est exécuté
- **THEN** les tests vérifient le message utilisateur, le prompt système, l’unicité de l’appel et la réponse

#### Scenario: Erreurs simulées
- **GIVEN** un fournisseur de test échoue, expire ou retourne une réponse vide
- **WHEN** les tests exécutent le parcours
- **THEN** chaque erreur est traduite vers le résultat contrôlé attendu
- **AND** aucune dépendance à un service LLM externe n’est requise
