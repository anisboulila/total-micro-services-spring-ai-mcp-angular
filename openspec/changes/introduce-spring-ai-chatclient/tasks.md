# Tasks

## 1. Vérifier les versions et créer le socle isolé

**Apprentissage :** comprendre où Spring AI se place dans le reactor et pourquoi ses versions doivent être alignées avec Spring Boot.  
**Résultat concret attendu :** un module vide `assistant-service` compilable, avec des versions vérifiées et sans code métier.

- [x] 1.1 Vérifier et consigner la version Spring AI/BOM compatible avec Spring Boot 3.5.10 ainsi que le starter Ollama réellement disponible ; vérifier la résolution Maven avec `mvn -N dependency:resolve` ou la commande équivalente, sans encore modifier le module applicatif. **Vérification :** les générations officielles Spring indiquent Spring AI `1.1.x` comme compatible avec Spring Boot `3.5.x`; le dernier patch OSS annoncé est `1.1.8`. Maven Central fournit le BOM `org.springframework.ai:spring-ai-bom:1.1.8` et `spring-ai-starter-model-ollama:1.1.8`. Un POM temporaire parenté par Spring Boot `3.5.10`, important le BOM `1.1.8` et déclarant ce starter, a résolu `spring-boot:3.5.10`, le starter `1.1.8` et les artefacts Ollama/ChatClient `1.1.8` avec `BUILD SUCCESS`.
- [x] 1.2 Vérifier localement la disponibilité d’Ollama, son endpoint par défaut et un modèle léger versionné utilisable pour la démonstration ; vérifier la commande de statut/pull choisie et consigner explicitement toute indisponibilité sans inventer de version. **Vérification :** `ollama` n’est présent ni dans le `PATH` ni comme processus, aucun port `11434` n’écoute, et `http://localhost:11434/api/tags` refuse la connexion (`curl` 7). L’endpoint Spring AI/Ollama par défaut est donc indisponible localement et aucun modèle installé ne peut être inventorié. SmolLM2 est identifié uniquement comme candidat de petite taille documenté par Ollama (variantes 135M, 360M et 1.7B), sans choisir de tag ni le télécharger dans cette étape. Les commandes prévues après installation sont `ollama --version`, `ollama list`, `ollama pull <modele:tag>` puis une lecture de `GET http://localhost:11434/api/tags`; le choix du modèle reste ouvert à la tâche 5.1.
- [x] 1.3 Créer le module Maven `assistant-service` avec la seule classe d’application Spring Boot et l’ajouter au reactor ; vérifier que `mvn -pl assistant-service -am test` compile et que les modules Customer restent inchangés. **Vérification :** le reactor inclut maintenant `assistant-service`; son POM contient uniquement `spring-boot-starter`, nécessaire à la compilation de la classe d’application, et aucune dépendance Web, Spring AI ou métier. `mvn -B -pl assistant-service -am test` a retourné `BUILD SUCCESS` avec zéro test dans ce module; les modules Customer et Gateway n’ont pas été modifiés ni exécutés par cette commande.
- [x] 1.4 Ajouter uniquement les dépendances nécessaires à Spring Boot Web, test et Spring AI/Ollama ; vérifier l’arbre de dépendances et l’absence de starters MCP, sécurité métier ou persistance. **Vérification :** le parent importe `spring-ai-bom:1.1.8`; `assistant-service` déclare `spring-boot-starter-web`, `spring-ai-starter-model-ollama` sans version et `spring-boot-starter-test` en scope test. `mvn -B -pl assistant-service -am test` et l’arbre compile ont réussi. Aucun starter MCP, Security, JDBC ou JPA n’est résolu. Spring AI 1.1.8 apporte transitivement le SDK `io.modelcontextprotocol.sdk:mcp-core:0.18.3` via le support ChatClient; ce n’est pas une activation MCP, aucun serveur/client MCP ni starter MCP n’existe dans ce jalon.
- [x] 1.5 Documenter les décisions de version, le rôle du module et son absence d’accès Customer/Gateway ; vérifier que le guide d’étape explique comment rejouer le build. **Vérification :** `docs/local-development.md` décrit le module isolé, Spring AI 1.1.8, le BOM, Ollama comme fournisseur prévu mais indisponible, les commandes reproductibles de build/arbre Maven, l’absence actuelle de ChatClient appel, outils, MCP, persistance et route Gateway, ainsi que la distinction entre SDK MCP transitif et fonctionnalité MCP activée. La documentation a été contrôlée sans inclure de secret ni résultat inventé.

## 2. Charger Spring AI sans appeler le modèle

**Apprentissage :** distinguer l’auto-configuration Spring, le bean de modèle, le bean `ChatClient` et l’existence réelle d’un serveur de modèle.  
**Résultat concret attendu :** le contexte applicatif teste la configuration sans exiger qu’Ollama soit démarré.

- [x] 2.1 Ajouter les propriétés minimales d’endpoint, de modèle et de timeout dans la configuration locale/test ; vérifier qu’aucune valeur secrète ni modèle exact non décidé n’est codé dans une classe. **Vérification :** `application.yml` configure l’endpoint Ollama via `OLLAMA_BASE_URL` (défaut local `http://localhost:11434`), le modèle via `OLLAMA_MODEL` sans choix de tag et le timeout via `ASSISTANT_CHAT_TIMEOUT` (défaut `30s`). `application-test.yml` fournit `test-model`, sentinelle de test et non modèle retenu. `mvn -B -pl assistant-service -am test` retourne `BUILD SUCCESS` et copie les deux ressources ; la recherche confirme qu’aucune de ces valeurs n’est codée dans une classe Java. `openspec validate introduce-spring-ai-chatclient` est valide.
- [x] 2.2 Démarrer le contexte Spring dans un test avec un double de fournisseur/model ; vérifier que les beans Spring AI requis existent et qu’aucune connexion Ollama n’est effectuée. **Vérification :** `AssistantServiceApplicationContextTest` démarre le contexte Spring sous le profil `test`, remplace `ChatModel` par un mock et vérifie qu’il s’agit du seul bean `ChatModel` et qu’aucun `call(Prompt)` ne lance d’inférence. L’endpoint de test `http://127.0.0.1:1` est volontairement injoignable ; le démarrage réussit sans exiger de serveur Ollama. `mvn -B -pl assistant-service -am '-Dtest=AssistantServiceApplicationContextTest' '-Dsurefire.failIfNoSpecifiedTests=false' test` retourne `BUILD SUCCESS` (2 tests, 0 échec).
- [x] 2.3 Construire explicitement un `ChatClient` depuis le client Spring AI configuré, sans prompt ni contrôleur applicatif ; vérifier dans un test que le client est injectable et distinct du modèle. **Vérification :** `ChatClientConfiguration` construit le bean avec le `ChatClient.Builder` auto-configuré par Spring AI, sans prompt, outil ni endpoint applicatif. Le test vérifie l’unicité et l’injection du bean `ChatClient`, sa distinction du mock `ChatModel` et l’absence d’appel `call(Prompt)`. Le builder consulte les options par défaut du modèle lors de la construction ; cela n’est pas une inférence. `mvn -B -pl assistant-service -am '-Dtest=AssistantServiceApplicationContextTest' '-Dsurefire.failIfNoSpecifiedTests=false' test` retourne `BUILD SUCCESS` (2 tests, 0 échec).
- [x] 2.4 Documenter le chemin de configuration properties → auto-configuration → `ChatClient`; vérifier que chaque terme peut être pointé vers un bean ou une propriété du code. **Vérification :** `docs/local-development.md` relie `application.yml` et ses variables, l’auto-configuration de `ChatModel`/`ChatClient.Builder`, puis `ChatClientConfiguration` et son bean. La recherche confirme que les propriétés et classes citées existent ; le guide précise l’absence d’inférence, d’outil et d’accès métier à ce stade. `openspec validate introduce-spring-ai-chatclient` retourne `Change ... is valid`.

## 3. Comprendre le premier appel `ChatClient`

**Apprentissage :** composer un prompt système et un message utilisateur, déclencher un appel synchrone et lire une réponse texte.  
**Résultat concret attendu :** un service de chat minimal appelle exactement une fois un modèle simulé et retourne sa réponse.

- [ ] 3.1 Définir un prompt système statique, court et versionné, sans règle métier ni donnée Customer ; vérifier par un test que le prompt est inclus et que sa version est identifiable.
- [ ] 3.2 Créer un service de chat lisible qui applique le prompt, transmet un message utilisateur au `ChatClient` et récupère le texte synchrone ; vérifier avec un double que modèle, prompt et message sont reçus une seule fois.
- [ ] 3.3 Traduire une réponse modèle vide ou inutilisable en erreur contrôlée dans le service ; vérifier qu’aucun texte n’est inventé et que la réponse n’est pas enregistrée.
- [ ] 3.4 Documenter avec un exemple de trace de test le flux prompt système → message utilisateur → réponse ; vérifier qu’il ne mentionne aucun outil ni accès métier.

## 4. Ajouter une entrée et une sortie minimales

**Apprentissage :** séparer validation HTTP, orchestration du chat et erreur du fournisseur sans créer de couche prématurée.  
**Résultat concret attendu :** une requête locale valide produit une réponse, tandis qu’une entrée invalide n’atteint jamais le modèle.

- [ ] 4.1 Définir le DTO d’entrée `{message}` et un format de sortie simple, avec une limite de longueur configurée ; vérifier la sérialisation JSON et la limite choisie par des tests de contrat.
- [ ] 4.2 Ajouter un point d’entrée HTTP local au service, sans ajout à la Gateway ni dépendance à Keycloak ; vérifier qu’un message valide retourne la réponse simulée.
- [ ] 4.3 Rejeter les messages absents, vides, espaces uniquement et trop longs avant le service de chat ; vérifier par tests que le modèle reçoit zéro appel pour chaque rejet.
- [ ] 4.4 Traduire erreur de fournisseur, timeout et réponse vide vers des réponses contrôlées sans URL interne ni stack trace ; vérifier les statuts/formats retenus et l’absence de retry automatique.
- [ ] 4.5 Documenter le contrat HTTP minimal, son caractère local et l’absence de route Gateway publique ; vérifier les exemples de requête/réponse avec des tests ou commandes reproductibles.

## 5. Vérifier le fournisseur local séparément

**Apprentissage :** distinguer la fiabilité des tests déterministes de la disponibilité d’un vrai serveur Ollama.  
**Résultat concret attendu :** une démonstration locale avec le modèle retenu, sans rendre la CI dépendante d’Ollama.

- [ ] 5.1 Ajouter une procédure locale optionnelle pour démarrer ou atteindre Ollama et vérifier le modèle/tag fixé ; vérifier la commande depuis un terminal neuf sans copier de secret.
- [ ] 5.2 Exécuter une demande réelle locale et conserver uniquement le résultat technique anonymisé ; vérifier que l’application répond et que le modèle, la version de Spring AI et le timeout sont consignés.
- [ ] 5.3 Réexécuter la suite standard avec Ollama arrêté ; vérifier qu’elle réussit grâce au double de modèle et qu’aucun test ne contient de dépendance réseau implicite.
- [ ] 5.4 Documenter les différences entre fournisseur simulé et fournisseur local réel ; vérifier que les assertions déterministes ne reposent pas sur le texte variable du LLM.

## 6. Clore et préparer le jalon Tool Calling

**Apprentissage :** vérifier les limites du socle avant d’ajouter une nouvelle capacité.  
**Résultat concret attendu :** une tranche Spring AI lisible, testée et prête à accueillir ultérieurement un premier outil Java.

- [ ] 6.1 Ajouter une recherche de non-régression prouvant l’absence de Tool Calling, MCP, Customer, historique, RAG, route Gateway et persistance dans ce change ; vérifier le résultat par inspection du module, de ses dépendances et des tests.
- [ ] 6.2 Rejouer les suites `assistant-service` et le reactor concerné ; vérifier qu’aucun module Customer ni test existant n’est cassé.
- [ ] 6.3 Mettre à jour la documentation pédagogique avec un schéma du flux, les choix faits, les décisions TD-11 résolues et celles encore différées ; vérifier que Tool Calling/MCP sont présentés comme étapes suivantes et non comme fonctionnalités de ce change.
- [ ] 6.4 Produire une courte checklist de passage vers la tâche 7.2 du backlog global ; vérifier que le prochain incrément puisse réutiliser `ChatClient` sans modifier le contrat de ce jalon.