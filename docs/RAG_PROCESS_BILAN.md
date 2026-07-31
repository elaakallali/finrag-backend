# FinRAG - Bilan court du processus RAG

## 1. Processus RAG complet

Le flux global du projet FinRAG est le suivant :

1. upload d'un document PDF depuis le frontend
2. stockage du fichier cote backend
3. parsing du PDF vers un Markdown exploitable
4. decoupage en sections
5. chunking du contenu
6. ajout de metadonnees aux chunks
7. generation des embeddings
8. stockage dans PostgreSQL + pgvector
9. recherche vectorielle dans `fin-reports` et/ou `fin-regulation`
10. reranking, deduplication et selection des sources
11. construction du contexte ou du prompt
12. generation de reponse ou fallback
13. retour de la reponse avec sources, score et pages si disponibles

## 2. Methodes de parsing testees / retenues

### Parsing teste

- extraction texte simple : trop bruittee pour les rapports financiers
- lecture bloc par bloc : meilleure preservation de la structure
- export Markdown : plus pratique pour conserver titres, paragraphes et tableaux

### Parsing retenu

La solution retenue est :

- parsing pilote par Python
- conversion du PDF vers un Markdown structure
- reutilisation du Markdown dans le backend Java pour le chunking

### Pourquoi cette methode

- meilleure preservation des titres et sections
- plus lisible pour le chunking
- plus adaptee aux tableaux financiers qu'un texte brut

### Limites constatees

- certains tableaux restent aplatis
- certaines lignes de tableaux restent difficiles a lire pour le LLM
- la qualite finale de la reponse depend beaucoup de cette etape

## 3. Methodes de chunking testees

### Classic chunking

Utilise pour :

- les tests simples
- le benchmark
- les comparaisons de tailles de chunks

### Dynamic chunking

Strategie principale du projet. Elle produit des chunks plus riches avec :

- `sectionTitle`
- `chunkType`
- `sourceName`
- `pageStart`
- `pageEnd`

### Strategies dynamiques essayees

- `markdown`
- `table-aware`
- `semantic`
- `size-based`

### Strategie la plus adaptee

La strategie la plus utile pour les rapports financiers a ete :

- `table-aware`

Elle permet de :

- mieux conserver les tableaux
- garder les labels et les valeurs ensemble
- limiter la perte de contexte sur les lignes financieres

## 4. Stores vectoriels

Deux vector stores ont ete crees :

- `fin-reports`
- `fin-regulation`

Objectif :

- separer les rapports financiers et les documents reglementaires
- permettre la recherche mono-store et multi-store

## 5. Recherche et construction de reponse

### Recherche implementees

- recherche mono-store dans `fin-reports`
- recherche mono-store dans `fin-regulation`
- recherche multi-store sur les deux stores

### Ce qui est fait apres la recherche

- fusion des resultats
- tri par score
- suppression des doublons
- selection des sources les plus utiles

### Prompt / reponse

Deux usages ont ete mis en place :

- `PromptBuilder` : retourne un prompt structure pret pour le LLM
- `ReportQaService` : genere directement une reponse finale avec sources

## 6. Chat reactif et historique

Le projet a evolue d'une simple page QA vers un chat conversationnel avec :

- conversations persistantes
- historique de messages utilisateur / assistant
- upload de rapport propre a chaque conversation
- streaming SSE via WebFlux

Pour le chat :

- WebFlux + `Flux`
- SSE avec `EventSource`

Pour l'ingestion :

- WebSocket pour le suivi de progression

## 7. Dependances principales utilisees

### Backend

- `spring-boot-starter-webflux`
- `spring-boot-starter-jdbc`
- `spring-ai-starter-model-ollama`
- `spring-ai-starter-model-openai`
- `spring-ai-starter-vector-store-pgvector`
- `postgresql`
- `lombok`

### Frontend

- Angular
- PrimeNG

### Base de donnees / vecteur

- PostgreSQL
- pgvector

## 8. Bilan de ce qui a ete teste

### Parsing

Teste :

- extraction brute
- parsing par blocs
- export Markdown

Retenu :

- parsing Python vers Markdown structure

### Chunking

Teste :

- classic chunking
- markdown
- table-aware
- semantic
- size-based

Retenu principalement :

- dynamic chunking
- `table-aware` pour les rapports financiers

### Retrieval

Teste / mis en place :

- retrieval mono-store
- retrieval multi-store
- benchmark de configurations `300 / 500 / 800` tokens avec overlap variable

### Reponse

Teste / mis en place :

- generation directe de reponse
- fallback
- PromptBuilder
- chat reactif avec streaming

## 9. Conclusion

Le projet FinRAG repose aujourd'hui sur :

- parsing PDF vers Markdown
- chunking multi-strategies
- double vector store
- recherche mono-store et multi-store
- PromptBuilder
- QA avec sources
- chat reactif avec historique

Les choix les plus utiles ont ete :

- le parsing structure
- la propagation des metadonnees
- le dynamic chunking
- la strategie `table-aware`
- la separation `fin-reports / fin-regulation`

Le point encore le plus sensible reste :

- la lecture correcte des tableaux financiers apres parsing
