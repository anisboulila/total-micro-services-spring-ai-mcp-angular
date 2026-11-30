# Spec Delta

## Purpose

Permettre d’apprendre le cycle Tool Calling avec un seul outil Java pédagogique, isolé du métier et protégé par des limites explicites. Le parcours complète le chat local sans modifier le contrat 7.1 sans outil.

## ADDED Requirements

### Requirement: Parcours Tool Calling isolé du chat sans outil
The system MUST expose a separate local/test conversation path for the Java Tool Calling demonstration while preserving the existing no-tool chat behavior.

#### Scenario: Conversation avec outil disponible
- **GIVEN** l’application utilise le profil `local` ou `test` et reçoit une demande valide sur le parcours Tool Calling
- **WHEN** le modèle demande l’outil pédagogique autorisé
- **THEN** le système exécute l’outil et retourne la réponse finale du modèle après réception du résultat structuré

#### Scenario: Chat de base inchangé
- **GIVEN** une demande est envoyée au parcours de chat existant
- **WHEN** le modèle traite cette demande
- **THEN** aucun outil n’est exposé ou exécuté
- **AND** le comportement sans outil de `basic-local-chat` est conservé

#### Scenario: Parcours non disponible hors des profils autorisés
- **GIVEN** l’application n’utilise ni le profil `local` ni le profil `test`
- **WHEN** un client tente d’accéder au parcours Tool Calling
- **THEN** ce parcours n’est pas exposé

### Requirement: Outil pédagogique à argument borné
The system MUST expose only one deterministic, side-effect-free Java tool with one bounded educational argument and a fixed, versioned structured result.

#### Scenario: Argument autorisé
- **GIVEN** le modèle fournit une valeur d’argument appartenant à l’ensemble pédagogique autorisé
- **WHEN** l’outil valide cet argument
- **THEN** l’outil s’exécute une seule fois
- **AND** retourne le résultat structuré versionné associé à cette valeur

#### Scenario: Argument absent, inconnu ou mal formé
- **GIVEN** le modèle fournit un argument absent, non autorisé ou mal formé
- **WHEN** la demande d’outil est validée
- **THEN** l’outil Java n’est pas exécuté
- **AND** le système retourne une erreur contrôlée sans inventer de résultat

#### Scenario: Aucun effet métier ou externe
- **GIVEN** l’outil pédagogique est exécuté avec un argument autorisé
- **WHEN** il produit son résultat
- **THEN** il ne lit ni ne modifie de donnée Customer ou Account
- **AND** il n’effectue aucun accès réseau, fichier ou écriture métier

### Requirement: Allow-list et limite d’exécution
The system MUST register only the explicitly authorized demonstration tool for this path and MUST allow at most one Java tool execution per user request.

#### Scenario: Appel autorisé unique
- **GIVEN** le modèle demande une fois l’outil autorisé avec un argument valide
- **WHEN** le système traite le cycle Tool Calling
- **THEN** une seule exécution Java est permise
- **AND** le résultat est renvoyé au modèle pour une réponse finale

#### Scenario: Outil inconnu ou non autorisé
- **GIVEN** le modèle demande un outil qui n’appartient pas à l’allow-list explicite
- **WHEN** le système évalue la demande
- **THEN** aucun code d’outil n’est exécuté
- **AND** le parcours se termine avec un résultat contrôlé

#### Scenario: Appel supplémentaire ou demande d’écriture
- **GIVEN** le modèle tente une deuxième exécution ou une opération d’écriture
- **WHEN** le système applique la limite et l’allow-list
- **THEN** l’exécution supplémentaire ou l’écriture est bloquée avant tout effet
- **AND** aucune nouvelle exécution Java n’est effectuée

### Requirement: Résultat structuré transmis sans fabrication locale
The system MUST validate the tool result before returning it to the model and MUST use the model’s final response only after that result has been supplied.

#### Scenario: Résultat conforme
- **GIVEN** l’outil retourne un résultat correspondant au contrat versionné
- **WHEN** le cycle Tool Calling se poursuit
- **THEN** le modèle reçoit ce résultat structuré
- **AND** le parcours retourne la réponse finale produite par le modèle

#### Scenario: Résultat invalide
- **GIVEN** le résultat de l’outil est absent ou ne respecte pas le contrat attendu
- **WHEN** le résultat est validé
- **THEN** il n’est pas présenté au modèle comme une donnée fiable
- **AND** le parcours retourne une erreur contrôlée sans fabriquer de résultat

### Requirement: Tests reproductibles du Tool Calling
The system MUST provide deterministic automated tests for the Tool Calling cycle without requiring Ollama or another live model server.

#### Scenario: Cycle nominal simulé
- **GIVEN** un modèle de test simule la demande d’outil autorisée puis une réponse finale
- **WHEN** le parcours Tool Calling est exécuté
- **THEN** les tests vérifient l’outil présenté, l’argument, l’exécution unique, le résultat retourné au modèle et la réponse finale

#### Scenario: Rejets simulés
- **GIVEN** le modèle simulé demande un argument invalide, un outil inconnu, une écriture ou un appel supplémentaire
- **WHEN** les tests exécutent le parcours
- **THEN** ils vérifient que l’outil n’est pas exécuté au-delà de l’appel autorisé
- **AND** le chat de base demeure sans outil
