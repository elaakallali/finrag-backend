# FinRAG - Processus RAG, Parsing, Chunking et Bilan Technique

## 1. Objectif du document

Ce document résume le processus RAG mis en place dans **FinRAG**, les méthodes de parsing et de chunking testées pendant le projet, ainsi que le bilan des dépendances, stratégies, choix retenus et limites observées.

Le périmètre couvre principalement :

- l'ingestion des rapports financiers dans `fin-reports`
- l'ingestion des documents réglementaires dans `fin-regulation`
- la recherche vectorielle mono-store et multi-store
- la construction de prompt
- la génération ou le fallback de réponse dans l'interface `Ask questions`

---

## 2. Vue d'ensemble du pipeline RAG

Le pipeline global suivi dans le projet est le suivant :

1. Upload d'un document PDF depuis le frontend
2. Stockage du fichier source sur disque côté backend
3. Parsing du PDF vers un Markdown exploitable
4. Découpage du Markdown en sections
5. Chunking selon une stratégie choisie
6. Enrichissement des chunks avec des métadonnées
7. Génération des embeddings
8. Stockage dans `pgvector`
9. Recherche par similarité sur un ou deux stores
10. Reranking et équilibrage des résultats
11. Construction du prompt ou génération directe de réponse
12. Retour de la réponse + sources + score + pages quand disponibles

---

## 3. Architecture générale

### 3.1 Stores vectoriels

Deux stores vectoriels sont utilisés :

- `fin_report_embeddings`
- `fin_regulation_embeddings`

Ils sont configurés dans [VectorStoreConfig.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/config/VectorStoreConfig.java) avec :

- `PgVectorStore`
- distance `COSINE_DISTANCE`
- index `HNSW`
- dimension `768`

### 3.2 Services centraux

Les services principaux impliqués dans le flux RAG sont :

- [ParsingService.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/ParsingService.java)
- [DocumentService.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/DocumentService.java)
- [AsyncIngestionService.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/AsyncIngestionService.java)
- [ChunkStorageService.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/ChunkStorageService.java)
- [SimilaritySearchService.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/SimilaritySearchService.java)
- [MultiStoreSearchService.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/MultiStoreSearchService.java)
- [PromptBuilderService.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/PromptBuilderService.java)
- [ReportQaService.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/ReportQaService.java)
- [BenchmarkService.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/BenchmarkService.java)

---

## 4. Parsing des PDF

### 4.1 Approche retenue

Le parsing n'est pas fait directement en Java. Le backend s'appuie sur une chaîne de parsing Python pilotée depuis Java.

Dans [ParsingService.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/ParsingService.java), le processus est :

1. le PDF uploadé est copié dans un fichier temporaire
2. le script `split_blocks.py` découpe le document en blocs
3. le script `parse_blocks.py` reconstruit un Markdown
4. le résultat final est lu depuis `output_final002.md`

### 4.2 Pourquoi cette approche

Cette approche a été choisie car :

- les PDF financiers sont souvent mal structurés
- le texte brut extrait directement perd trop d'information
- les tableaux et sections doivent être mieux conservés
- le Markdown obtenu est plus simple à re-chunker côté Java

### 4.3 Limites observées

Les principales limites constatées pendant le projet :

- certains tableaux restent aplatis en une ligne ou en pseudo-table Markdown
- certains titres ou sous-sections peuvent être partiellement dégradés
- les pages ne sont pas toujours disponibles de façon homogène selon le mode de chunking
- un tableau correct visuellement dans le PDF peut devenir ambigu pour le LLM après parsing

---

## 5. Découpage en sections et métadonnées de page

Après parsing, le Markdown est découpé en sections avec :

- `SectionSplitter`
- `PageMetadataResolver`
- `SectionBlock`
- `PageRange`

Dans [DocumentService.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/DocumentService.java), le backend tente d'associer :

- `sectionTitle`
- `pageStart`
- `pageEnd`

à chaque chunk ou groupe de chunks.

Cette étape a été importante pour :

- l'affichage des sources dans le frontend
- l'amélioration de la traçabilité
- l'exploitation des pages dans les réponses

---

## 6. Chunking : méthodes testées et implémentées

Le projet a distingué deux grandes familles :

- **classic chunking**
- **dynamic chunking**

### 6.1 Classic chunking

Le classic chunking suit ce schéma :

1. le document est découpé en sections
2. une stratégie classique retourne une liste de sections texte
3. `TokenChunkingAdjuster.applyClassic(...)` redécoupe selon `maxTokens` et `overlapTokens`

Le classic chunking est utilisé dans :

- `ingestReport(...)`
- `ingestRegulation(...)`
- le benchmark en mode `classic`

### 6.2 Dynamic chunking

Le dynamic chunking produit directement des `DocumentChunkDto` enrichis avec :

- `chunkId`
- `sourceName`
- `sectionTitle`
- `chunkType`
- `pageStart`
- `pageEnd`
- `content`

Il est utilisé dans :

- `ingestReportDynamic(...)`
- `ingestRegulationDynamic(...)`
- le benchmark en mode `dynamic`

### 6.3 Stratégies dynamiques disponibles

Les stratégies dynamiques gérées via [ChunkingStrategyType.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/enums/ChunkingStrategyType.java) sont :

- `markdown`
- `table-aware`
- `semantic`
- `size-based`

Un alias `fixed-size` redirige vers `size-based`.

---

## 7. Détail des stratégies de chunking

### 7.1 Markdown chunking

Implémentation :

- [MarkdownChunkingStrategy.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/MarkdownChunkingStrategy.java)

Principe :

- séparer texte et tableaux
- chunker le texte avec overlap
- chunker les tableaux par groupes de lignes

Paramètres codés :

- `MAX_TEXT_CHARS = 1200`
- `TEXT_OVERLAP = 150`
- `MAX_TABLE_ROWS = 15`

Avantages :

- bonne base générale
- respecte les sections
- conserve les tableaux comme chunks distincts

Limites :

- les tableaux restent parfois trop larges pour une bonne interprétation LLM
- un tableau complet peut encore contenir trop de valeurs parasites

### 7.2 Table-aware chunking

Implémentation :

- [TableAwareChunkingStrategy.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/TableAwareChunkingStrategy.java)

Principe :

- détecter les lignes Markdown de tableau
- chunker les tableaux plus finement
- ajouter une ligne de contexte avant un tableau quand c'est utile

Paramètres codés :

- `MAX_TEXT_CHARS = 900`
- `TEXT_OVERLAP = 100`
- `MAX_TABLE_ROWS = 8`

Avantages :

- meilleure précision sur les questions financières tabulaires
- contexte plus propre pour les tableaux
- plus adapté aux bilans, comptes de résultat, annexes

Limites :

- si le parsing initial dégrade déjà le tableau, cette stratégie ne peut pas tout corriger
- les tableaux aplatis restent difficiles à interpréter pour le LLM

### 7.3 Semantic chunking

Implémentation :

- [SemanticChunkingStrategy.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/SemanticChunkingStrategy.java)

Principe :

- découper en paragraphes
- puis en blocs plus sémantiques
- puis, si besoin, en phrases

Paramètres codés :

- `MAX_CHARS = 1400`
- `MIN_CHARS = 250`

Avantages :

- utile pour le texte narratif
- bon pour les explications, règles, commentaires comptables

Limites :

- moins pertinent pour les tableaux chiffrés
- risque de noyer une valeur importante dans un bloc plus large

### 7.4 Size-based chunking

Implémentation :

- [SizeBasedChunkingStrategy.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/SizeBasedChunkingStrategy.java)

Principe :

- chunking purement basé sur la taille
- sans logique sémantique spécifique

Paramètres codés :

- `MAX_CHARS = 1000`
- `OVERLAP = 120`

Avantages :

- simple
- stable
- utile comme baseline de comparaison

Limites :

- ne comprend ni tableaux ni structure métier
- moins performant sur les questions précises de finance

---

## 8. Classic vs Dynamic : bilan

### 8.1 Classic

Points forts :

- simple à expliquer
- adapté pour une première ingestion
- compatible avec benchmark sur tailles de chunk et overlap

Points faibles :

- moins riche en métadonnées
- pages parfois moins bien propagées
- moins précis sur les tableaux

### 8.2 Dynamic

Points forts :

- plus riche en métadonnées
- distingue `TEXT` et `TABLE`
- meilleur candidat pour l'affichage des sources
- plus flexible pour les futures améliorations

Points faibles :

- plus complexe
- dépend fortement de la qualité du parsing Markdown
- peut générer des chunks encore trop denses pour le LLM

### 8.3 Choix le plus pertinent

Pour les rapports financiers et les questions chiffrées, le projet s'est progressivement orienté vers :

- un parsing Markdown piloté par Python
- un chunking dynamique
- une préférence pour les approches `table-aware` et `markdown`

---

## 9. Ajustement par tokens

Le projet utilise `TokenChunkingAdjuster` pour faire varier :

- la taille des chunks
- l'overlap

Cela a permis de comparer plusieurs configurations dans le benchmark, notamment sur :

- `300` tokens
- `500` tokens
- `800` tokens

avec overlap variable selon le ratio fourni.

L'objectif de cette étape était de mesurer :

- la pertinence de la recherche
- le score du top chunk
- le hit rate par catégorie

---

## 10. Benchmark mis en place

Le benchmark est implémenté dans [BenchmarkService.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/BenchmarkService.java).

### 10.1 Entrées du benchmark

- un rapport PDF
- un fichier Excel de questions/réponses attendues
- une liste de stratégies
- une liste de tailles de chunks
- une liste d'overlap ratios
- un `topK`
- un mode `classic` ou `dynamic`

### 10.2 Ce que mesure le benchmark

Pour chaque combinaison :

- temps de chunking
- temps d'indexation
- nombre de chunks
- hit rate global
- hit rate par catégorie
- score du top résultat
- rang auquel la bonne réponse est retrouvée

### 10.3 Logique de matching

Le benchmark compare la réponse attendue avec les chunks retrouvés via :

- inclusion directe du texte attendu
- comparaison compacte des nombres
- couverture de tokens

Cette méthode permet une évaluation plus réaliste qu'un simple match exact.

---

## 11. Stockage vectoriel et métadonnées

Les chunks sont convertis en `Document` Spring AI dans [ChunkStorageService.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/ChunkStorageService.java).

Métadonnées ajoutées au stockage :

- `chunk`
- `total`
- `source`
- `filename`
- `documentType`
- `sourceName`
- `sectionTitle`
- `chunkType`
- `pageStart`
- `pageEnd`
- `mode`
- `strategy`
- `ingestionKey`
- `maxTokens`
- `overlapTokens`

Ces métadonnées sont essentielles pour :

- filtrer lors du benchmark
- afficher les sources dans le frontend
- supprimer une ingestion via `ingestionKey`

---

## 12. Recherche vectorielle mono-store

La recherche mono-store est faite par [SimilaritySearchService.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/SimilaritySearchService.java).

Principe :

- construire un `SearchRequest`
- interroger un seul vector store
- retourner :
  - `content`
  - `metadata`
  - `score`

Usage :

- benchmark mono-store sur `REPORT`
- recherche réglementaire seule
- base de la recherche multi-store

---

## 13. Recherche multi-store

La recherche multi-store est gérée par [MultiStoreSearchService.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/MultiStoreSearchService.java).

### 13.1 Principe

Le service :

1. lance une recherche parallèle sur `REPORT`
2. lance une recherche parallèle sur `REGULATION`
3. fusionne les résultats
4. déduplique
5. rerank selon l'intention de la question
6. équilibre la sélection finale

### 13.2 Classification d'intention

Les intentions actuellement prises en compte :

- `AMOUNT`
- `YES_NO`
- `EVOLUTION`
- `CONFORMITY`
- `LOANS`
- `PROVISIONS`
- `EXPLANATION`
- `MULTI_SOURCE`

### 13.3 Signaux utilisés pour le reranking

Le score final ne repose plus uniquement sur la similarité vectorielle. Il combine aussi :

- présence de nombres
- présence de dates
- chunk de type table
- nature comptable du contenu
- nature réglementaire du contenu
- caractère comparatif
- caractère narratif générique
- références légales
- recouvrement lexical avec les termes de la question

### 13.4 Bilan du multi-store

Ce mécanisme a été introduit pour :

- mieux traiter les questions mêlant rapport et réglementation
- éviter qu'un store inutile pollue tous les résultats
- favoriser `REPORT` pour les questions purement financières
- favoriser `REGULATION` pour les questions de conformité

Limite observée :

- même si la recherche retrouve le bon chunk, le LLM peut encore échouer à lire un tableau mal formé

---

## 14. PromptBuilder

Le `PromptBuilder` est implémenté dans [PromptBuilderService.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/PromptBuilderService.java).

Son rôle :

- appeler la recherche multi-store
- assembler un contexte structuré
- produire un prompt prêt à être soumis à un LLM

Chaque source injectée dans le prompt contient :

- store d'origine
- fichier
- pageStart
- pageEnd
- score
- contenu raccourci

Le PromptBuilder correspond principalement à l'objectif de fusion et préparation du contexte multi-store.

---

## 15. Génération de réponse dans Ask Questions

La génération QA côté utilisateur est gérée dans [ReportQaService.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/ReportQaService.java).

### 15.1 Flux QA

1. lancer la recherche multi-store
2. sélectionner les meilleurs chunks
3. construire un prompt
4. appeler le `ChatClient`
5. attendre la réponse du modèle
6. si échec, timeout ou réponse vide, retourner un fallback

### 15.2 Comportement de fallback

Si le modèle :

- n'est pas disponible
- timeout
- renvoie du vide
- lève une erreur

alors le système retourne :

- la phrase de fallback
- le meilleur passage extrait

Cela a permis d'éviter une erreur bloquante côté utilisateur.

### 15.3 Limites observées

Les difficultés majeures rencontrées :

- les tableaux aplatis sont parfois mal interprétés par le LLM
- certains modèles locaux sont lents
- un bon chunk récupéré n'implique pas forcément une bonne réponse générée

---

## 16. Modèles et fournisseurs testés

Le projet a prévu une abstraction permettant plusieurs fournisseurs, visibles dans [application.yaml](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/resources/application.yaml).

### 16.1 Fournisseurs prévus

- `ollama`
- `openai`

### 16.2 Modèles / pistes testées pendant le projet

Pendant les essais de développement, plusieurs pistes ont été explorées :

- modèles locaux via Ollama
- famille `llama`
- famille `qwen`
- fournisseurs compatibles OpenAI
- tentatives avec Kimi / Moonshot

### 16.3 Bilan génération

Constat principal :

- le problème principal n'était pas toujours le store vectoriel
- dans plusieurs cas, le bon chunk était trouvé
- mais la génération échouait sur des tableaux mal structurés ou prenait trop de temps

---

## 17. Asynchrone, progression et historique

### 17.1 Ingestion asynchrone

[AsyncIngestionService.java](C:/Users/elaka/Downloads/FinRAG-dev-linked/src/main/java/com/talan/finrag/service/impl/AsyncIngestionService.java) gère :

- mise en file d'une ingestion
- exécution en tâche de fond
- suivi des états
- annulation
- stockage d'un snapshot du fichier

Étapes exposées :

- `QUEUED`
- `PARSING`
- `CHUNKING`
- `EMBEDDING`
- `STORING`
- `DONE`
- `FAILED`
- `CANCELLED`

### 17.2 Historique d'ingestion

Le projet conserve un historique via :

- `IngestionHistoryRepository`
- `IngestionHistoryService`

### 17.3 Historique des questions

Le projet conserve également un historique des questions posées via :

- `SearchHistoryRepository`
- `SearchHistoryService`

Cet historique contient :

- la question
- la réponse générée
- les sources
- le `topK`
- la date

---

## 18. Migration WebFlux

Le backend a été migré vers :

- `spring-boot-starter-webflux`

Cette migration a été faite pour préparer :

- SSE
- streaming de chat
- architecture plus réactive pour le suivi de progression et le futur historique conversationnel

En parallèle :

- la configuration CORS a été adaptée
- la partie websocket de progression d'ingestion a été migrée vers WebFlux

---

## 19. Dépendances principales

Les dépendances les plus importantes du backend sont :

- `spring-boot-starter-webflux`
- `spring-boot-starter-jdbc`
- `spring-ai-starter-model-ollama`
- `spring-ai-starter-model-openai`
- `spring-ai-starter-vector-store-pgvector`
- `postgresql`
- `lombok`
- `reactor-test`
- `poi-ooxml`

### 19.1 Rôle de chaque dépendance

- `webflux` : API backend réactive
- `jdbc` : accès SQL simple, utilisé pour les historiques et suppressions ciblées
- `spring-ai` : modèles de chat, embeddings, vector store
- `pgvector` : recherche vectorielle en base PostgreSQL
- `poi-ooxml` : lecture du fichier Excel de benchmark

---

## 20. Stratégies testées et retenues : bilan synthétique

### 20.1 Ce qui a été testé

- parsing PDF brut versus parsing Markdown piloté par scripts Python
- classic chunking versus dynamic chunking
- `markdown`
- `table-aware`
- `semantic`
- `size-based`
- tailles de chunks `300`, `500`, `800`
- overlap variable
- recherche mono-store
- recherche multi-store
- génération locale via modèles Ollama
- fournisseurs compatibles OpenAI

### 20.2 Ce qui a été le plus utile

- parsing Python vers Markdown
- enrichissement des pages et sections
- dynamic chunking avec métadonnées riches
- stratégies `markdown` et `table-aware`
- benchmark structuré par tailles et overlap
- multi-store search avec reranking par type de question

### 20.3 Ce qui reste sensible

- interprétation des tableaux financiers par le LLM
- qualité du parsing en amont
- compromis entre chunks complets pour l'utilisateur et chunks plus courts pour le LLM
- temps de génération des modèles locaux

---

## 21. Recommandations pour la suite

Les prochaines améliorations les plus pertinentes seraient :

- améliorer la reconstruction structurelle des tableaux dès le parsing
- stocker des représentations tabulaires plus propres par ligne métier
- envoyer au LLM des extraits plus courts et plus ciblés que les chunks complets
- ajouter du streaming SSE pour l'expérience chat
- faire évoluer l'historique des questions vers un vrai historique conversationnel
- continuer à comparer les performances selon type de question

---

## 22. Conclusion

Le projet FinRAG a progressivement évolué d'un pipeline RAG simple vers une architecture plus complète, intégrant :

- parsing PDF spécialisé
- chunking multi-stratégies
- benchmark comparatif
- double store vectoriel
- recherche multi-store
- prompt building
- QA avec fallback
- ingestion asynchrone
- historique d'ingestion et historique des questions
- migration WebFlux

Le point le plus critique identifié n'est pas seulement la recherche vectorielle, mais surtout la **qualité structurelle du texte produit après parsing**, en particulier pour les tableaux financiers.

En conséquence, la meilleure direction d'amélioration reste :

- améliorer le tableau dès le parsing
- conserver une structure plus exploitable pour la recherche et la génération

