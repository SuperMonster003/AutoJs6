******

### Historique des Versions

******

# v6.8.1

###### 2026/12/23 - Version finale, le projet n'est plus maintenu

* `Astuce` AutoJs6 a annoncé l'arrêt définitif de sa maintenance le 2/12/2026, et 6.8.1 est la dernière version; le code source, la documentation et les discussions passées restent sur GitHub, et les dépôts seront archivés en lecture seule en 12/2026
* `Astuce` Le domaine autojs6.com n'appartiendra plus au projet après son expiration le 23/3/2027, et la documentation en ligne et les liens courts des anciennes versions cesseront alors de fonctionner; fiez-vous aux adresses sur GitHub, la nouvelle adresse de la documentation est https://supermonster003.github.io/AutoJs6-Documentation/
* `Astuce` Le plugin Pinyin4j 1.4.0 et le plugin Java Libraries 1.0.0 nécessitent AutoJs6 6.8.1; après la mise à niveau, les scripts peuvent de nouveau utiliser directement leurs classes Java (comme net.sourceforge.pinyin4j.PinyinHelper, org.apache.commons.lang3.StringUtils), avec la même écriture qu'avant 6.8.0, et les applications empaquetées peuvent aussi inclure ces classes
* `Astuce` Les applications empaquetées ne contiennent plus les fonctions réservées à AutoJs6; les modules qui nécessitent un plugin, comme camera, gallery et terminal, ne sont pas disponibles dans les applications empaquetées et leurs appels échouent avec PACKAGED_APP_UNAVAILABLE
* `Fonctionnalité` Boîte de dialogue "Plugin requis", pour lister les plugins manquants lorsqu'un script échoue faute de plugins; un appui sur "Installer" ouvre l'assistant d'installation des plugins avec ces plugins sélectionnés (en arrière-plan, une notification est envoyée à la place et le journal indique un lien d'installation)
* `Fonctionnalité` Les listes de plugins du centre des plugins et de l'onglet Plugins de l'accueil permettent le filtrage par catégorie: une rangée d'étiquettes au-dessus de la liste affiche chaque catégorie avec son nombre de plugins, utilisable avec la recherche, le filtre et le tri (AutoJs4 Runtime passe dans "Environnements d'exécution de scripts", Bundled Libraries et Java Libraries dans la nouvelle catégorie "Bibliothèques de scripts")
* `Fonctionnalité` Les listes de plugins du centre des plugins, de l'onglet Plugins de l'accueil et de l'assistant d'installation des plugins peuvent s'afficher sur plusieurs colonnes, et celles du centre des plugins et de l'onglet Plugins peuvent aussi être scindées en panneaux, chacun avec sa propre catégorie, son filtre, son tri et sa recherche (par défaut, le nombre de colonnes suit la largeur de la liste, et il peut aussi être réglé séparément en portrait et en paysage; sur les colonnes étroites, les boutons passent dans le menu "Plus" et l'état est indiqué par la couleur du nom et des icônes) (accès: menu du centre des plugins > Affichage multicolonne)
* `Fonctionnalité` Le centre des plugins peut mettre à jour en une fois tous les plugins qui ont une mise à jour: le nombre de plugins concernés et leur taille totale s'affichent au-dessus de la liste, et un appui sur "Tout mettre à jour" ouvre la liste des mises à jour, puis, après confirmation, télécharge et installe un à un les plugins cochés (l'opération peut être arrêtée en cours de route, et les paquets d'installation déjà téléchargés sont conservés; les plugins désactivés restent désactivés après la mise à jour)
* `Fonctionnalité` Les listes de plugins du centre des plugins et de l'onglet Plugins de l'accueil prennent en charge la sélection multiple par appui long, pour activer, désactiver, mettre à jour, installer, désinstaller et masquer par lots les plugins sélectionnés, ainsi qu'afficher ou masquer leur icône du lanceur (chaque opération ne s'applique qu'aux plugins concernés, et le nombre de plugins traités et ignorés est indiqué à la fin)
* `Fonctionnalité` Interrupteur "Précharger les paquets de mise à jour" et option "Cache des paquets" sur la page des paramètres globaux du centre des plugins: le premier télécharge à l'avance les nouvelles versions des plugins avec la vérification quotidienne des mises à jour sur un réseau non limité, la seconde permet de voir et de supprimer les paquets d'installation téléchargés (le préchargement nécessite d'activer "Vérifier automatiquement les mises à jour des plugins") (accès: menu du centre des plugins > Paramètres globaux)
* `Fonctionnalité` La page de paramètres d'un plugin du centre des plugins ajoute "Ouvrir les paramètres du plugin", "Historique des versions" et "A propos du plugin et du développeur", pour ouvrir respectivement la page de paramètres propre au plugin (comme le port et le jeton de MCP Server), voir les changements de chaque version, et voir les informations sur les développeurs et ouvrir la page du projet; les plugins tiers peuvent déclarer leur propre page de paramètres dans leur manifeste (voir Documentation du projet > [Entrée de la page de paramètres du plugin](https://supermonster003.github.io/AutoJs6-Documentation/#/plugins?id=%e6%8f%92%e4%bb%b6%e8%ae%be%e7%bd%ae%e9%a1%b5%e5%85%a5%e5%8f%a3))
* `Fonctionnalité` Option "Choisir l'ABI à télécharger et installer" dans le menu de la boîte de dialogue des détails d'un plugin, pour choisir à la main la version ABI du plugin à télécharger (les éléments non applicables sont grisés avec la raison); le choix d'ABI est mémorisé pour chaque plugin et repris pour les mises à jour suivantes, et l'on peut revenir à "Automatique" (accès: centre des plugins > détails du plugin > menu > Choisir l'ABI à télécharger et installer)
* `Fonctionnalité` Les scripts peuvent de nouveau utiliser directement les classes Java exportées par les plugins officiels, avec la même écriture qu'avant 6.8.0 (actuellement Pinyin4j du plugin Pinyin4j 1.4.0 ou ultérieur, et Apache Commons Lang3, Commons IO et Jackson du plugin Java Libraries 1.0.0 ou ultérieur); lorsque le plugin n'est pas installé ou pas activé, ou qu'une bibliothèque Java qui n'est plus intégrée depuis 6.8.0 est utilisée, le message d'erreur est suivi des instructions d'installation ou du module de remplacement
* `Fonctionnalité` Les applications empaquetées peuvent inclure les paquets Java des plugins officiels utilisés par les scripts (actuellement ceux des plugins Pinyin4j et Java Libraries), si bien que l'appareil qui exécute l'application empaquetée n'a plus besoin d'installer ces plugins (les plugins correspondants doivent être installés et activés sur l'appareil qui empaquette; si l'inclusion échoue, la boîte de dialogue de réussite de l'empaquetage en indique la raison)
* `Fonctionnalité` Module alarms, pour créer, modifier, supprimer et consulter des alarmes, contrôler les alarmes qui sonnent, utiliser des minuteurs et un chronomètre, et associer des scripts aux alarmes ou écouter les événements d'alarme dans les scripts (nécessite le plugin 3-Chime Alarm; les minuteurs et le chronomètre nécessitent la version 1.1.0 ou ultérieure)
* `Fonctionnalité` Le module alarms prend en charge les jours fériés et les défis d'arrêt: alarms.holidays permet de consulter les jours fériés et les jours ouvrés de récupération, et les alarmes peuvent sauter les jours fériés ou ne sonner que les jours ouvrés; à la création d'une alarme, on peut exiger de résoudre un calcul, de secouer le téléphone ou de saisir un texte avant de pouvoir l'arrêter (les jours fériés nécessitent 3-Chime Alarm 1.2.0, et les défis d'arrêt la version 1.3.0 ou ultérieure)
* `Fonctionnalité` alarms.system, pour régler des alarmes et des minuteurs via l'application d'horloge du système, ouvrir la liste des alarmes ou des minuteurs, arrêter ou reporter une alarme qui sonne, et obtenir la prochaine alarme du système (aucun plugin requis; le résultat réel dépend de l'application d'horloge du système)
* `Fonctionnalité` Module camera, pour lister les caméras, afficher un aperçu dans une interface ou une fenêtre flottante, analyser les images une à une (chaque image peut être transmise directement aux modules ocr, barcode, etc. pour la reconnaissance), prendre des photos et contrôler le flash, le zoom, l'exposition et la mise au point (nécessite le plugin 3-Prism Camera) (voir Exemples de code > 3-Prism Camera)
* `Fonctionnalité` Modules video et audio (aussi accessibles sous $video / $audio), pour le traitement vidéo et audio: découpe, concaténation, changement de vitesse, transcodage, capture d'images, création de GIF, sous-titres, mixage, etc., également utilisables dans les scripts Node.js et Bun (nécessite le plugin 3-Slate Studio; pour les scripts Bun, activer "Vidéo et audio Bun" dans les paramètres du plugin Bun Runtime) (voir Exemples de code > 3-Slate Studio)
* `Fonctionnalité` video.record et audio.record, pour enregistrer l'écran (avec, au choix, le son du microphone ou celui lu par l'appareil) et enregistrer l'audio; le fichier n'est enregistré à l'emplacement cible qu'après l'arrêt, et aucun fichier ne reste en cas d'annulation ou d'erreur, comme pour le module recorder des scripts Node.js et Bun (aucun plugin requis; appeler images.requestScreenCapture avant d'enregistrer l'écran)
* `Fonctionnalité` Module xlsx (aussi accessible sous $xlsx), pour lire, écrire, convertir, fusionner, scinder et chiffrer des fichiers de tableur xlsx/xlsm/xls/csv/tsv/ods, modifier des feuilles de calcul cellule par cellule, produire des rapports en remplissant un modèle avec des données, ajouter des graphiques, rendre des tableaux sous forme d'images et afficher des tableaux dans une visionneuse (nécessite le plugin 3-Tally Sheet; les modèles, les graphiques, les images et ods nécessitent la version 1.1.0 ou ultérieure) (voir Exemples de code > 3-Tally Sheet)
* `Fonctionnalité` Module pdf (aussi accessible sous $pdf), pour lire les informations, le texte et le sommaire des fichiers PDF, rendre des pages en images, fusionner, scinder et réordonner des pages, créer des PDF à partir d'images, de texte ou de HTML, chiffrer, remplir des formulaires, ajouter des filigranes et des numéros de page, compresser, modifier les propriétés du document et transformer des documents numérisés en PDF interrogeables par reconnaissance de texte (nécessite le plugin 3-Paper PDF; les formulaires, les filigranes, la compression et les PDF interrogeables nécessitent la version 1.1.0 ou ultérieure, et les PDF interrogeables nécessitent aussi un plugin OCR quelconque) (voir Exemples de code > 3-Paper PDF)
* `Fonctionnalité` Les applications empaquetées prennent en charge les modules xlsx et pdf, qui nécessitent le plugin 3-Tally Sheet ou 3-Paper PDF à l'exécution (les autorisations requises sont ajoutées automatiquement lors de l'empaquetage; les projets Node.js doivent déclarer la capacité files, et les projets Bun doivent déclarer xlsx.control ou pdf.control dans hostCapabilities)
* `Fonctionnalité` La page "Construire un APK" ajoute les options "Langues à conserver" et "Services système", pour ne garder qu'une partie des langues de l'interface afin de réduire la taille, ou pour ne pas déclarer le service d'accessibilité ou le service d'écoute des notifications, de sorte que l'application empaquetée n'apparaisse pas dans les listes correspondantes du système (nécessite le plugin APK Builder Template 1.3.0 ou ultérieur)
* `Fonctionnalité` Le menu de la page de configuration du projet ajoute "Utiliser les clés canoniques", qui renomme en une fois en clés canoniques les clés de project.json écrites sous forme d'alias (comme package, version_code, splashText), sans changer les réglages (voir Documentation du projet > [Utiliser les clés canoniques](https://supermonster003.github.io/AutoJs6-Documentation/#/projectConfig?id=%e6%94%b9%e7%94%a8%e8%a7%84%e8%8c%83%e9%94%ae%e5%90%8d)) _[`issue #598`](https://github.com/SuperMonster003/AutoJs6/issues/598)_
* `Fonctionnalité` Les plugins officiels peuvent ouvrir le code qu'ils génèrent dans l'éditeur AutoJs6 comme nouveau script non enregistré, que l'utilisateur enregistre après confirmation
* `Fonctionnalité` L'exportation, l'importation et la sauvegarde périodique de la page "Gérer les paramètres d'AutoJs6" prennent en charge les paramètres des plugins officiels; les plugins contenant des clés ou des jetons sont décochés par défaut et enregistrés chiffrés, et settings.categories et settings.export peuvent aussi lister et exporter les paramètres des plugins (nécessite la prise en charge par le plugin, d'abord 3-Macaw Speech 1.5.0, MCP Server 1.3.0 et 3-Stove Agent 1.4.0 ou ultérieur) (voir Documentation du projet > [Paramètres](https://supermonster003.github.io/AutoJs6-Documentation/#/settings))
* `Fonctionnalité` Packs compagnons (fichiers .aj6pack), qui réunissent dans un seul fichier des plugins officiels, des paramètres, le profil d'autorisations et les scripts du répertoire de travail, pour installer les plugins, importer les paramètres, demander les autorisations et écrire les fichiers en une seule fois sur un appareil où AutoJs6 vient d'être installé (les identifiants sont enregistrés chiffrés, et le pack est vérifié et confirmé avant d'être appliqué) (accès: Paramètres > Gérer les paramètres d'AutoJs6 > Exporter un pack compagnon / Appliquer un pack compagnon) (voir Documentation du projet > [Companion Pack](https://supermonster003.github.io/AutoJs6-Documentation/#/companionPack))
* `Fonctionnalité` Les packs compagnons peuvent être déployés depuis un ordinateur via adb sur un ou plusieurs appareils: avec la ligne de commande autojs6-companion (paquet npm) sur l'ordinateur, une seule commande installe AutoJs6 et les plugins, accorde les autorisations, importe les paramètres et écrit les fichiers, en général sans aucune touche sur l'appareil (nécessite d'activer le débogage USB) (voir Documentation du projet > [Companion Pack](https://supermonster003.github.io/AutoJs6-Documentation/#/companionPack?id=从电脑部署))
* `Fonctionnalité` Option "Vider le cache du centre des plugins" sur la page "Les options du développeur", pour vider l'index en ligne, les informations sur les plugins installés, les paquets d'installation téléchargés et le cache des icônes (accès: Paramètres > Développeur > Les options du développeur > Cache et réinitialisation)
* `Fonctionnalité` Option "Zone de capture d'écran" sur la page Paramètres, pour choisir une seule application ou l'écran entier dans la fenêtre d'autorisation de capture d'écran sous Android 14 et versions ultérieures (écran entier par défaut; lors de la capture d'une seule application, les coordonnées des captures peuvent différer de celles de l'écran) (accès: Paramètres > Script en cours d'exécution) _[`issue #591`](https://github.com/SuperMonster003/AutoJs6/issues/591)_
* `Fonctionnalité` La notification du "Service de capture d'écran en avant-plan" indique qui capture actuellement (nom du fichier de script, titre de la page web, nom du client MCP ou du plugin) et ajoute un bouton "Stop" pour terminer toutes les sessions de capture d'écran (utile sur les systèmes comme HyperOS qui n'offrent aucun moyen d'arrêter la capture d'écran) _[`issue #601`](https://github.com/SuperMonster003/AutoJs6/issues/601)_
* `Fonctionnalité` Option "Redémarrer en cas de blocage" sur la page Paramètres, pour redémarrer automatiquement AutoJs6 lorsque son thread principal reste sans réponse pendant la durée choisie (par exemple un script qui boucle sans fin sur le thread UI), et option "Rapports de blocage" dans les options du développeur pour consulter les rapports écrits (60 secondes par défaut; au plus 2 redémarrages automatiques en 10 minutes) (accès: Paramètres > Script en cours d'exécution)
* `Fonctionnalité` Débogage des scripts AutoJs6 (TypeScript compris) et des scripts Node.js avec VS Code et d'autres débogueurs compatibles avec le protocole Debug Adapter Protocol (DAP) via le plugin 3-Probe Debugger, avec points d'arrêt, points de journalisation, points d'arrêt de données, exécution pas à pas, pile d'appels et inspection des variables; les scripts peuvent savoir s'ils sont en cours de débogage avec le module debugging (les points d'arrêt de données nécessitent le plugin 1.1.0 ou ultérieur; le débogage avec VS Code nécessite le plugin VSCode 1.3.0 ou ultérieur; le débogage des scripts Node.js nécessite aussi le plugin Node.js Runtime 2.2.0 ou ultérieur) (voir Exemples de code > 3-Probe Debugger) _[`issue #62`](https://github.com/SuperMonster003/AutoJs6/issues/62)_
* `Fonctionnalité` Commutateur "Service de débogage" dans le tiroir de l'accueil, pour démarrer le service de débogage du plugin 3-Probe Debugger auquel les débogueurs se connectent, et "Exécuter en débogage" dans le gestionnaire de fichiers et l'éditeur, pour qu'un script attende la connexion d'un débogueur avant de s'exécuter (nécessite le plugin 3-Probe Debugger)
* `Fonctionnalité` Panneau de débogage en bas de l'éditeur de code pendant le débogage, avec quatre pages, "Variables", "Surveillance", "Pile d'appels" et "Points d'arrêt", qui prend en charge les points d'arrêt conditionnels, les points de journalisation et les points d'arrêt de données (pause quand la valeur change); les points d'arrêt et les expressions surveillées sont enregistrés avec le fichier, et les points d'arrêt des threads secondaires et des callbacks de minuteurs arrêtent aussi l'exécution (avec le moteur Ace, poser un point d'arrêt par appui long sur un numéro de ligne nécessite le plugin Ace Editor 2.51.0 ou ultérieur)
* `Fonctionnalité` Le module speech prend en charge le chargement à l'avance et la conservation des moteurs vocaux (speech.prepare et l'option keepLoaded), les sessions de réveil en arrière-plan, la lecture et l'écriture des mots de réveil permanents (speech.resident), dont l'action peut être l'exécution d'un script, et les résultats de reconnaissance peuvent inclure les horodatages de chaque mot, pour créer des sous-titres (nécessite 3-Macaw Speech 1.6.0 ou ultérieur; les horodatages nécessitent la version 1.7.0 ou ultérieure) (voir Documentation du projet > [Parole](https://supermonster003.github.io/AutoJs6-Documentation/#/speech))
* `Fonctionnalité` Option autoYield de la méthode speech.wake, pour céder le microphone pendant qu'une autre application (enregistreur, saisie vocale d'un clavier, etc.) enregistre et reprendre quand elle s'arrête; méthodes pause/resume des sessions de réveil, méthodes pause/resume et propriété paused de l'objet speech.resident, pour mettre en pause la détection du mot de réveil et libérer le microphone; option autoYield de la méthode speech.resident.set, pour choisir si le mot de réveil permanent cède le microphone quand une autre application enregistre; quand une autre application enregistre et que le plugin ne peut pas ouvrir le microphone ou ne reçoit que du silence, le code d'erreur est MICROPHONE_BUSY (nécessite 3-Macaw Speech 1.7.0 ou ultérieur) (voir Documentation du projet > [Parole](https://supermonster003.github.io/AutoJs6-Documentation/#/speech))
* `Fonctionnalité` Favoris et éléments récents du gestionnaire de fichiers, pour garder les répertoires et fichiers fréquents et lister les fichiers et répertoires ouverts récemment; les entrées peuvent être réordonnées par glisser, épinglées et retirées, et l'on peut choisir si toucher une entrée l'ouvre directement ou va à l'emplacement du fichier (les répertoires récents nécessitent d'activer "Enregistrer les dossiers") (accès: menu du chemin > Favoris / Récents, Paramètres > Explorateur de fichiers)
* `Fonctionnalité` La liste de fichiers du gestionnaire de fichiers peut s'afficher sur plusieurs colonnes, et la page Fichiers principale peut aussi être scindée en panneaux, chacun avec son propre répertoire et son propre historique de navigation avant et arrière, avec copie et déplacement directs de fichiers entre panneaux (par défaut, le nombre de colonnes suit la largeur de la liste, et le nombre de colonnes et de panneaux peut aussi être réglé séparément en portrait et en paysage) (accès: menu du chemin > Affichage multicolonne, Paramètres > Explorateur de fichiers > Affichage multicolonne)
* `Fonctionnalité` Les listes de la page Fichiers principale du gestionnaire de fichiers, du centre des plugins et de l'onglet Plugins de l'accueil se règlent par pincement: rapprocher les doigts ajoute une colonne et les écarter en retire une (en mode scindé, c'est le nombre de panneaux qui change), et la barre flottante affichée en bas pendant le pincement permet de changer de mode d'affichage et d'ajuster le nombre
* `Fonctionnalité` Page "Personnaliser les éléments du menu" du gestionnaire de fichiers, pour régler l'ordre, l'affichage et le regroupement des éléments des menus de fichier et de dossier (appui long et glisser pour réordonner, retour aux valeurs par défaut en une touche) (accès: menu de fichier / dossier > Plus > Personnaliser les éléments du menu, Paramètres > Explorateur de fichiers > Personnaliser les éléments du menu)
* `Fonctionnalité` Les menus de fichier et de dossier ajoutent un menu de premier niveau pour chaque plugin, qui regroupe les actions du plugin (comme le menu "AutoJs4", affiché seulement quand le plugin AutoJs4 Runtime est installé); "Historique des versions", "Envoyer" et "Ouvrir par d'autres apps" passent dans "Plus", et l'élément "Installer AutoJs4 Runtime" est supprimé (le plugin s'installe depuis le centre des plugins)
* `Fonctionnalité` Le gestionnaire de fichiers permet d'ouvrir des fichiers de tableur xlsx/xlsm/xls/csv/tsv/ods via le plugin 3-Tally Sheet et d'appliquer les outils de tableur aux fichiers ods (sans le plugin, un message propose de l'installer depuis le centre des plugins; ods nécessite le plugin 3-Tally Sheet 1.1.0 ou ultérieur)
* `Fonctionnalité` Le gestionnaire de fichiers permet d'ouvrir les fichiers PDF via le plugin 3-Paper PDF, et le menu d'un fichier PDF propose "Créer un PDF interrogeable", qui applique la reconnaissance de texte à un PDF numérisé et crée dans le même dossier une copie interrogeable (sans le plugin, un message propose de l'installer depuis le centre des plugins; "Créer un PDF interrogeable" nécessite le plugin 3-Paper PDF 1.1.0 ou ultérieur et un plugin OCR quelconque)
* `Correction` Dans certaines boîtes de dialogue, le soulignement d'un champ de saisie affichant une erreur restait de la couleur du thème, en décalage avec l'étiquette déjà passée à la couleur d'erreur
* `Correction` Problème où "Sauvegarde des raccourcis" remplaçait "Plugins" dans le menu de raccourcis de l'icône de l'application; rétablissement de l'accès au Centre des plugins avec un style cohérent pour l'icône et le libellé
* `Correction` Avec le thème clair, les éléments indisponibles des menus de la barre d'outils avaient la même couleur que les éléments disponibles et étaient difficiles à distinguer
* `Correction` Avec le mode nuit réglé sur "Suivre le système", lorsque le thème clair ou sombre du système avait été changé pendant qu'AutoJs6 ne fonctionnait pas, certaines icônes et couleurs du centre des plugins et d'autres écrans gardaient l'ancien thème à la réouverture
* `Correction` Dans une disposition de droite à gauche, les titres de catégorie de la page des paramètres et des pages similaires étaient alignés à gauche lorsqu'ils affichaient un texte écrit de gauche à droite, à l'inverse de l'alignement des éléments de paramètres
* `Correction` Le lancement d'un script via Intent avec un chemin local sans le préfixe file:// affichait "Impossible de traiter le fichier", et les options de app.startActivity / app.intent étaient ignorées lorsqu'elles recevaient des chaînes concaténées à l'exécution, de sorte que l'application cible ne pouvait pas accéder à la page indiquée _[`issue #587`](https://github.com/SuperMonster003/AutoJs6/issues/587)_
* `Correction` Les écouteurs des événements de touche, de toucher, de notification et autres du module events s'exécutaient sur le thread UI, si bien qu'un appel à click y rendait l'application non réactive et que les appels à findOne et aux méthodes similaires échouaient _[`issue #590`](https://github.com/SuperMonster003/AutoJs6/issues/590)_
* `Correction` AutoJs6 plantait, en désactivant aussi le service d'accessibilité, lorsqu'une fonction JS passée comme interface Java (comme l'écouteur de view.setOnClickListener) levait une exception sur le thread UI (désormais seul le script fautif est arrêté)
* `Correction` currentPackage / currentActivity / currentComponent renvoyaient encore pendant un moment l'application précédente après le retour au lanceur ou le retour à une application depuis les applications récentes, et levaient une exception qui interrompait le script après l'arrêt inattendu du service utilisateur de Shizuku (voir Documentation du projet > [Application au premier plan](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=%e5%89%8d%e5%8f%b0%e5%ba%94%e7%94%a8%e7%9a%84%e5%88%a4%e5%ae%9a-foreground-app)) _[`issue #585`](https://github.com/SuperMonster003/AutoJs6/issues/585)_
* `Correction` Les minuteurs setTimeout / setInterval ne s'exécutaient jamais lorsqu'un écouteur était lent (par exemple l'écouteur de l'événement output d'un processus shell.spawn qui écrit sans arrêt)
* `Correction` Plusieurs scripts ou moteurs qui capturaient l'écran en même temps s'interrompaient mutuellement, si bien que les captures échouaient et que la fenêtre d'autorisation réapparaissait sans cesse; captureScreen attendait longtemps puis renvoyait une image périmée après le démarrage d'une autre recopie ou d'un autre enregistrement d'écran; et la capture d'écran asynchrone plantait parfois _[`issue #551`](https://github.com/SuperMonster003/AutoJs6/issues/551)_
* `Correction` hasService de shizuku.state pouvait rester à false alors que Shizuku était en cours d'exécution et avait accordé l'autorisation, et les commandes shizuku exécutées avant la connexion de Shizuku signalaient à tort "Pas de permission pour accéder à Shizuku" (elles attendent désormais la connexion, puis indiquent "Shizuku n'est pas en cours d'exécution ou pas encore connecté" si la connexion n'est toujours pas établie)
* `Correction` Après l'octroi de l'autorisation "Accès aux statistiques d'utilisation" par une commande adb, le tiroir de l'accueil et l'Assistant des permissions l'affichaient toujours comme non accordée, et auto.setFlags avec useUsageStats signalait encore cette autorisation comme manquante
* `Correction` Le module http conservait l'ancien mode de connexion après l'activation, la désactivation ou le changement du proxy du système, et client.proxy défini à null ne suivait pas le proxy du système
* `Correction` Le moteur Rhino pouvait lever une exception lors de la lecture de la pile d'appels d'un objet Error (comme new Error().stack) dans une fonction async
* `Correction` Les fichiers source enregistrés dans l'éditeur pendant l'exécution d'un projet Node.js étaient restaurés à leur contenu du début de l'exécution une fois celle-ci terminée
* `Correction` Un appui long était déclenché à tort lorsque le défilement de la liste ou le changement d'onglet de l'accueil commençait sur une icône de plugin dans le centre des plugins; les options du menu du bouton flottant de l'accueil ne pouvaient pas être touchées lorsque le menu était rouvert pendant sa fermeture; passer à l'onglet Plugins juste après l'ouverture de l'accueil pouvait provoquer un plantage; l'icône "Centre des plugins" du menu du bouton flottant était trop petite; et après la recréation de la page, un appui long sur le bouton flottant dans les autres onglets ouvrait encore le centre des plugins
* `Correction` Après le chargement de la liste des plugins, l'indication de liste vide du centre des plugins et de l'onglet Plugins de l'accueil restait parfois affichée par-dessus la liste des plugins
* `Correction` L'accueil était redessiné en continu tant que le message de bienvenue était affiché, ce qui augmentait la consommation de la batterie
* `Correction` L'état d'activation d'un plugin nouvellement installé ou dont l'interrupteur venait d'être activé dans le centre des plugins n'était pas enregistré lorsqu'AutoJs6 était arrêté juste après, et un plugin activé était désactivé définitivement lorsque sa signature était momentanément illisible (par exemple pendant une réinstallation par-dessus)
* `Correction` Après un échec ponctuel de connexion du centre des plugins à un plugin, les appels de scripts à ce plugin signalaient sans cesse qu'il "n'est pas activé dans le Centre des plugins" ou signalaient à tort "Plugin manquant" (le plugin est désormais d'abord reconnecté; si la connexion reste impossible, la liste affiche "Désactivé temporairement" et la raison pour ce plugin, ce qui le distingue d'une désactivation manuelle)
* `Correction` Le centre des plugins proposait des mises à jour de plugins nécessitant une version plus récente d'AutoJs6, après lesquelles le plugin ne pouvait plus être activé (ces mises à jour ne sont désormais plus proposées tant que la version d'AutoJs6 ne satisfait pas l'exigence, et la version requise est indiquée avant l'installation)
* `Correction` Sur les émulateurs x86_64 avec traduction ARM (comme MuMu Player), les plugins comme OpenCV, ImageQuant et 3-Block Compose choisissaient leurs bibliothèques natives selon les ABI de l'appareil au lieu de l'ABI du processus AutoJs6, et ne pouvaient donc pas être chargés (les téléphones ordinaires ne sont pas concernés)
* `Correction` L'assistant d'installation des plugins indiquait comme annulé un plugin pourtant installé lorsque "Arrêter l'installation" était touché au moment où son installation se terminait
* `Correction` Lorsqu'une autre application était enregistrée comme installateur d'APK sur l'appareil (comme MT Manager), un choix d'application s'affichait avant chaque installation d'un plugin ou d'un APK (l'installation est désormais confiée directement à l'installateur du système)
* `Correction` Les détails des mises à jour de plugins ne s'affichaient pas dans la langue de l'application, et l'historique des versions était vide ou omettait des versions
* `Correction` Après la désactivation du commutateur Serveur MCP avant la fin de son démarrage, toute réactivation échouait, et le commutateur était désactivé lorsque le système arrêtait de force le plugin MCP Server (le plugin est désormais réveillé et reconnecté automatiquement; si le rétablissement est momentanément impossible, la raison et des conseils de réglage s'affichent)
* `Correction` Lorsque le commutateur de MCP Server n'avait jamais été basculé dans le centre des plugins, l'ouverture des paramètres de MCP Server depuis le tiroir de l'accueil menait à la page de paramètres du plugin du centre des plugins au lieu de la page de paramètres propre au plugin _[`MCP Server #3`](https://github.com/SuperMonster003/AutoJs6-Plugin-MCP-Server/issues/3)_
* `Correction` Lorsque le système bloquait la connexion entre AutoJs6 et les plugins officiels (comme les restrictions de démarrage associé et d'arrière-plan de vivo / ColorOS / Flyme et des systèmes similaires), le commutateur Serveur MCP et le centre des plugins n'affichaient qu'un message vague ou en anglais, et il fallait appuyer deux fois sur "Activer" ("Connexion bloquée par le système" s'affiche désormais avec les éléments à autoriser dans les paramètres du système, et la page de paramètres correspondante peut être ouverte directement) _[`MCP Server #3`](https://github.com/SuperMonster003/AutoJs6-Plugin-MCP-Server/issues/3)_
* `Correction` Lorsqu'un plugin compagnon d'accessibilité (comme 3-Adapt A11y) était réglé pour suivre AutoJs6, son service d'accessibilité était désactivé après un arrêt forcé du plugin par le système et devait être réactivé manuellement (AutoJs6 le réactive désormais avec ses propres autorisations Root, "Écriture des paramètres sécurisés" ou Shizuku)
* `Correction` La connexion entre AutoJs6 et le plugin n'était jamais libérée lorsque 3-Stove Agent était déconnecté avant la fin de la connexion, qu'on quittait prématurément la navigation dans une archive, qu'on interrompait l'empaquetage ou qu'une opération appelant un plugin était annulée juste au moment de la connexion
* `Correction` Lorsque les répertoires de scripts définis dans le plugin 3-Stove Agent ne respectaient pas les règles, la première connexion signalait seulement un délai dépassé sans en donner la raison, et les scripts appelant un plugin IA ainsi que les tâches 3-Stove Agent attendaient la fin du délai complet de la requête avant d'échouer lorsque le plugin ne pouvait pas être connecté (la raison est désormais donnée immédiatement, et ai.agent.status indique aussi pourquoi la connexion a échoué) _[`issue #589`](https://github.com/SuperMonster003/AutoJs6/issues/589)_
* `Correction` Lorsque le système suspendait le processus du plugin APK Builder pendant l'empaquetage d'une application, la boîte de dialogue d'empaquetage restait figée sans aucun avertissement, et une annulation pendant l'étape de signature était traitée comme un échec de l'empaquetage (nécessite le plugin APK Builder Template 1.3.0 ou ultérieur)
* `Correction` Lorsque l'éditeur de code utilisait le moteur Ace, une réponse lente du moteur faisait enregistrer ou exécuter le texte d'avant les modifications, et après une mise à jour du plugin Ace Editor pendant l'exécution d'AutoJs6, chaque ouverture de fichier chargeait deux fois le moteur et affichait brièvement un écran blanc
* `Correction` Sous Android 7.x, lorsque l'éditeur de code utilisait le moteur JsDroidEditor, un appui sur la zone de texte n'affichait pas le clavier virtuel, et l'enregistrement des scripts échouait avec fchmod EPERM, sans possibilité d'enregistrer sous vers le stockage externe
* `Correction` L'application plantait après un passage en arrière-plan ou l'ouverture d'une autre page, comme la page des journaux, lorsque l'éditeur de code contenait d'importantes modifications non enregistrées
* `Correction` Lorsque l'éditeur de code utilisait le moteur JsDroidEditor, "Formater le code" signalait toujours un échec, et le formatage coupait les séparateurs numériques, les littéraux BigInt et les membres privés de classe, ce qui provoquait des erreurs de syntaxe (en cas d'échec, le formatage en indique désormais la raison et le code reste inchangé)
* `Correction` "Copier" dans la page des journaux bloquait l'interface lorsqu'il y avait beaucoup de journaux, et ne copiait rien sur certains appareils (la partie la plus récente que le presse-papiers peut contenir est désormais copiée, avec le nombre d'entrées indiqué, et l'on peut aussi choisir "Partager" ou "Exporter en fichier")
* `Correction` Le commutateur du mode serveur se désactivait immédiatement de lui-même à l'activation sous Android 17 et versions ultérieures, le mode serveur ne pouvait pas être activé lorsque la découverte sur le réseau local ne démarrait pas, et l'adresse affichée n'était pas mise à jour après un changement de réseau (une explication s'affiche désormais lorsque l'autorisation "Réseau local" manque, et la raison est indiquée lorsque l'activation est impossible) _[`issue #600`](https://github.com/SuperMonster003/AutoJs6/issues/600)_
* `Correction` Lors de transferts de données volumineuses avec le plugin VSCode ou JetBrains, AutoJs6 considérait à tort que l'autre partie ne répondait plus et coupait la connexion; les projets sans packageName ou champs similaires ne pouvaient pas être exécutés via le plugin VSCode; et l'environnement d'exécution (runtime) n'était pas libéré à la fin de l'exécution (la raison de l'échec de l'extraction d'un projet s'affiche désormais dans la sortie de VSCode) _[`issue #597`](https://github.com/SuperMonster003/AutoJs6/issues/597)_
* `Correction` Traductions erronées ou manquantes de certains textes dans l'interface multilingue
* `Correction` Lorsque "Source de la documentation" était réglée sur "Documents en ligne", l'ouverture des pages de documentation autres que l'accueil affichait une erreur 404
* `Correction` Sous Android 7.0, la documentation en ligne ne se chargeait pas, et les scripts échouaient à la validation du certificat en accédant aux adresses HTTPS de github.io et autojs6.com
* `Correction` Les options de lancement de project.json écrites sous la forme hideLogs, hideSplash, etc. produisaient l'effet inverse du réglage dans les applications empaquetées, et leur valeur s'inversait à chaque enregistrement de la configuration du projet; les valeurs déjà inversées ne sont pas corrigées automatiquement, vérifiez-les une fois ou passez à l'écriture logsVisible et similaires _[`issue #596`](https://github.com/SuperMonster003/AutoJs6/issues/596)_
* `Correction` Lorsque project.json contenait des erreurs de format impossibles à réparer automatiquement, les options écrites avec certains noms de clés, des guillemets simples, des échappements, des valeurs sans guillemets, des commentaires ou des virgules superflues étaient ignorées et prenaient leur valeur par défaut, et les clés de même nom dans node, bun ou agent étaient lues à tort comme la configuration du projet (voir Documentation du projet > [Noms de clés et règles de lecture](https://supermonster003.github.io/AutoJs6-Documentation/#/projectConfig?id=%e9%94%ae%e5%90%8d%e4%b8%8e%e8%af%bb%e5%8f%96%e8%a7%84%e5%88%99))
* `Correction` Après un enregistrement sur la page de configuration du projet, le dossier du projet s'affichait comme un fichier de type inconnu (icône en point d'interrogation avec une taille, sans boutons "Exécuter" et "Éditer") lorsque le gestionnaire de fichiers revenait au dossier parent du projet
* `Correction` Après un changement de la langue de l'interface, les actions fournies par les plugins dans les menus du gestionnaire de fichiers gardaient leur nom dans la langue précédente, et toucher ces actions pendant l'actualisation de la liste des plugins ne les exécutait pas
* `Correction` "Copier vers" du gestionnaire de fichiers copiant sans fin un répertoire dans lui-même ou dans l'un de ses sous-répertoires (un message indique désormais que ce n'est pas possible, pour le déplacement aussi)
* `Correction` Pendant la sélection multiple dans le gestionnaire de fichiers et le centre des plugins, les messages apparaissant en bas recouvraient la barre d'outils de sélection multiple et empêchaient de toucher ses boutons
* `Correction` Dans le gestionnaire de fichiers, la position de défilement de la liste se décalait et les catégories repliées se dépliaient de nouveau après le retour à un répertoire précédent, l'entrée en écran partagé ou sa sortie, ou la recréation de la page
* `Correction` Après le choix de Shizuku dans le gestionnaire de fichiers, l'éditeur de code et ailleurs, aucune explication n'apparaissait en cas de refus dans la boîte de dialogue d'autorisation, et choisir de nouveau Shizuku après un refus avec l'option de ne plus demander ne produisait aucune réaction
* `Correction` La page du gestionnaire de fichiers suggérait seulement Shizuku ou Root, sans la cause de l'échec, lorsque la lecture d'un répertoire restreint comme Android/data avec Shizuku ou Root échouait
* `Correction` Le curseur et les poignées de sélection des champs de saisie ouverts ensuite (comme ceux des interfaces de scripts) prenaient la couleur du thème dès qu'elle avait été appliquée à ceux d'un autre champ de saisie (Android 10 et versions ultérieures)
* `Correction` Lorsque le project.json d'une application empaquetée n'incluait pas les autorisations requises par le service d'avant-plan, la capture d'écran ou le lancement au démarrage, l'activation de "Service d'avant-plan" provoquait un plantage, la capture d'écran n'échouait qu'après l'acceptation de l'autorisation, ou l'application ne se lançait pas au démarrage sans aucune indication (ces autorisations sont désormais toujours conservées lors de l'empaquetage, et leur absence est expliquée directement; les applications déjà empaquetées doivent être empaquetées à nouveau avec le plugin APK Builder Template 1.3.0 ou ultérieur) _[`issue #594`](https://github.com/SuperMonster003/AutoJs6/issues/594)_
* `Correction` Les applications empaquetées ne voyaient pas les autres applications sous Android 11 et versions ultérieures, et app.launch / launchApp renvoyaient false pour des applications installées; de plus, app.launchApp ne lançait pas celle qui a un point d'entrée de lancement lorsque plusieurs applications portent le même nom (les applications déjà empaquetées doivent être empaquetées à nouveau avec le plugin APK Builder Template 1.3.0 ou ultérieur) (voir Documentation du projet > [app.launchApp](https://supermonster003.github.io/AutoJs6-Documentation/#/app?id=app-launchapp-appname))
* `Correction` Lorsque le service d'accessibilité d'une application empaquetée était désactivé, l'invite demandait de choisir AutoJs6 au lieu de l'application empaquetée elle-même; les applications empaquetées ne lisaient pas useFeatures et ne pouvaient donc pas utiliser continuation; et avec "Le démarrage nécessite un accès au stockage partagé" activé, elles plantaient dès l'apparition de la demande d'accès au stockage (les applications déjà empaquetées doivent être empaquetées à nouveau avec le plugin APK Builder Template 1.3.0 ou ultérieur) (voir Documentation du projet > [auto.waitFor](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=auto-waitfor))
* `Amélioration` Le premier accès aux paquets et classes Java après le chargement de dex / jar / aar à l'exécution, ainsi que la première création d'objets de classes Java générées à l'exécution comme JavaAdapter, sont nettement plus rapides
* `Amélioration` Les sessions de capture d'écran sont partagées dans le processus AutoJs6: les captures d'écran des scripts, des scripts enfants, des scripts Node.js et Bun, des pages web, de MCP Server, etc. partagent une seule autorisation et ne s'interrompent plus mutuellement, et images.getScreenCaptureOptions indique si la session est partagée et le nombre de participants (désactivable dans les paramètres) (accès: Paramètres > Script en cours d'exécution > Partage de la session de capture d'écran)
* `Amélioration` Lorsque plusieurs scripts partagent une session de capture d'écran, un seul enregistrement d'écran est autorisé à la fois: un autre script qui démarre un enregistrement reçoit une erreur indiquant celui qui enregistre, et pendant l'enregistrement, captureScreen des autres scripts renvoie l'image en cours d'enregistrement
* `Amélioration` images.captureScreen est plus rapide: sur un écran immobile, la dernière image est renvoyée presque immédiatement, plusieurs scripts qui capturent l'écran en même temps ne font plus la queue, et lorsqu'aucune nouvelle image n'est disponible (par exemple écran éteint), la capture précédente est renvoyée plus vite; cela s'applique aussi aux captures d'écran des scripts Node.js et Bun
* `Amélioration` Après le refus ou l'expiration de la demande automatique de capture d'écran de images.captureScreen, la fenêtre d'autorisation ne réapparaît plus à répétition au cours de la même exécution, et une exception indiquant la raison est levée à la place (un appel explicite à images.requestScreenCapture permet de refaire la demande) _[`issue #601`](https://github.com/SuperMonster003/AutoJs6/issues/601)_
* `Amélioration` Lorsque le script principal d'un projet ne se trouve pas à la racine du projet, les modules chargés par require avec un chemin relatif dans le script principal sont d'abord recherchés à la racine du projet, puis, s'ils sont introuvables, dans le répertoire du script principal
* `Amélioration` app.launch / launchPackage / launchApp affichent un avertissement dans la console lorsque le lancement échoue ou risque d'être bloqué par le système, avec la raison et la marche à suivre (par exemple l'autorisation "afficher par-dessus d'autres applications" manquante), sans changer la valeur de retour (voir Documentation du projet > [Échecs de lancement](https://supermonster003.github.io/AutoJs6-Documentation/#/app?id=%e5%90%af%e5%8a%a8%e5%a4%b1%e8%b4%a5%e6%88%96%e7%95%8c%e9%9d%a2%e6%9c%aa%e6%89%93%e5%bc%80-launch-failures))
* `Amélioration` client.proxy du module http accepte des chaînes comme "host:port", "socks5://host:port" et "direct", les options de requête ajoutent proxy, qui ne s'applique qu'à la requête en cours, et une valeur incorrecte provoque une erreur qui liste les écritures acceptées (voir Documentation du projet > [HttpRequestBuilderOptions](https://supermonster003.github.io/AutoJs6-Documentation/#/httpRequestBuilderOptionsType?id=p-proxy))
* `Amélioration` Les options targetBytes et quality de gallery.convert peuvent être utilisées pour une sortie PNG, afin d'obtenir un PNG compressé avec perte (nécessite 3-Maple Image 3.5.0 ou ultérieur)
* `Amélioration` Les téléchargements de plugins sont plus fiables: lorsque raw.githubusercontent.com est injoignable, la liste des plugins est récupérée depuis le miroir jsDelivr; un téléchargement interrompu est relancé automatiquement et reprend là où il s'est arrêté; en cas de nouvel échec, les détails de l'échec s'affichent, et l'on peut copier le lien de téléchargement ou télécharger avec le navigateur ou le gestionnaire de téléchargements du système
* `Amélioration` Le centre des plugins télécharge désormais en arrière-plan les installations et les mises à jour, affiche la progression dans l'élément de liste et peut télécharger plusieurs plugins à la fois, sans interruption lorsqu'on quitte le centre des plugins; avant l'installation, la taille, le nom de paquet, la version et la signature du paquet d'installation sont vérifiés, et les paquets vérifiés sont conservés, si bien qu'une nouvelle installation après une annulation ou un échec ne nécessite pas de nouveau téléchargement
* `Amélioration` Les éléments de la liste du centre des plugins sont plus compacts: deux boutons fixes à droite, l'action principale (bouton d'installation ou interrupteur d'activation) et "Plus"; la couleur du titre du plugin indique les états comme nouvellement installé, échec d'activation ou désactivé; et un appui ailleurs sur l'élément affiche les détails
* `Amélioration` Dans le centre des plugins, les plugins utilisant l'ancien SDK installés sur l'appareil mais absents de l'index des plugins (comme les plugins de l'époque d'Auto.js Pro) affichent désormais "[ Plugin utilisant l'ancien SDK ]" à la place de la description, au lieu de "[ Description Inconnue ]"
* `Amélioration` Ajustements de la page de paramètres d'un plugin du centre des plugins: "Afficher l'icône du lanceur" ne peut pas être activé pour un plugin sans entrée de lanceur, "Masquer le plugin" devient l'interrupteur "Afficher le plugin", l'ordre des groupes est modifié, et "Protection avancée" de 3-Adapt A11y n'apparaît qu'à partir d'Android 17
* `Amélioration` La page d'instructions d'utilisation d'un plugin permet de copier séparément le contenu, le Markdown ou les blocs de code choisis, et la page d'historique des versions a pour sous-titre le nom du plugin et affiche hors ligne l'historique des versions inclus dans le plugin
* `Amélioration` Lorsque le plugin TypeScript Engine refuse de compiler (par exemple avec un WebView système trop ancien), la première ligne de la console et le toast affichent désormais la raison donnée par le plugin au lieu d'indiquer systématiquement que le plugin de compilation TypeScript est indisponible
* `Amélioration` Dans l'assistant d'installation des plugins, l'option de description des plugins est activée par défaut et le choix est mémorisé, d'autres plugins peuvent être cochés depuis tout profil prédéfini, et une sélection modifiée à la main affiche "Personnalisé"
* `Amélioration` Le menu du centre des plugins et l'assistant d'installation des plugins proposent une option "Passer de 6.7 à 6.8", pour ouvrir le guide de mise à niveau de la documentation du projet (fonctions désormais fournies par des plugins et plugins correspondants, signification des erreurs courantes, que faire en cas d'échec de l'installation d'un plugin, etc.)
* `Amélioration` Les téléchargements interrompus des modèles de génération de code et des polices de l'éditeur sont relancés automatiquement et reprennent là où ils se sont arrêtés, et lorsqu'une adresse de téléchargement échoue, la suivante est utilisée
* `Amélioration` Les boutons, cases à cocher, boutons radio, champs de saisie et liens des boîtes de dialogue sans couleur propre suivent la couleur du thème (ils étaient toujours bleus) et sont ajustés automatiquement selon le fond de la boîte de dialogue pour rester bien visibles (les boîtes de dialogue créées par les scripts avec le module dialogs ne changent pas)
* `Amélioration` La page Paramètres ajoute une catégorie "Développeur", qui affiche l'entrée "Les options du développeur" auparavant masquée; les options du développeur sont réorganisées, "Paramètres du service d'IA" et "Paramètres de messagerie" se règlent désormais dans l'interface des plugins 3-Stone AI et 3-Stamp Mail eux-mêmes, et "Jeton GitHub" passe dans Paramètres du centre des plugins > Source de plugins en ligne
* `Amélioration` Le bouton "Commentaires" de la page "À propos" devient "GitHub" (qui ouvre la page d'accueil du projet); l'explication affichée par appui long sur le paramètre "A propos de l'application et du développeur" perd le bouton "Rejoindre le groupe", et cette explication ainsi que celle du paramètre "Source de la documentation" indiquent qu'AutoJs6 n'est plus maintenu
* `Amélioration` La liste "Licences" de la page "À propos" est complétée avec les bibliothèques open source réellement utilisées par AutoJs6 et leurs licences (21 éléments existants, 43 ajoutés)
* `Amélioration` Les restrictions des paramètres d'accessibilité peuvent être levées automatiquement via Shizuku ou Root, le gestionnaire du service d'accessibilité ne les met en évidence que lorsqu'elles sont confirmées, et la marche à suivre manuelle est indiquée lorsqu'elles ne peuvent pas être levées
* `Amélioration` auto(mode) (comme auto("fast")) s'assure, comme auto(), que le service d'accessibilité est activé: s'il ne l'est pas et ne peut pas être activé automatiquement, il ouvre les paramètres d'accessibilité et arrête le script (voir Documentation du projet > [auto](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=auto-mode))
* `Amélioration` Les journaux de la page des journaux restent consultables après un redémarrage de l'application ou son arrêt par le système, la page conserve la position de défilement et la taille du texte après avoir été recréée, et un appui long sur une entrée permet d'en sélectionner plusieurs pour les copier ou les partager
* `Amélioration` L'avertissement du journal indiquant que l'environnement d'exécution (runtime) d'un script "n'a pas été libéré" précise l'emplacement de la page de diagnostic de la mémoire, qu'un simple appui ouvre
* `Amélioration` Le mode client et le mode serveur reconnaissent le plugin AutoJs6 JetBrains (pour IntelliJ IDEA, WebStorm, etc.): les messages et les gestionnaires affichent le nom et la version de l'IDE, le début et la fin des scripts sont signalés à l'IDE, et le bouton d'arrêt de l'IDE peut arrêter le script
* `Amélioration` Lorsque le projet d'une application à empaqueter ou l'emplacement de sortie se trouve dans le stockage partagé et qu'AutoJs6 n'a pas l'autorisation "Accès à tous les fichiers", une boîte de dialogue l'explique et permet d'accorder l'autorisation directement
* `Amélioration` Lorsque seul "V1" est choisi comme schéma de signature sur la page "Construire un APK", la boîte de dialogue d'échec de l'empaquetage en explique la raison (une application signée uniquement avec V1 ne peut pas être installée sur Android 11 et versions ultérieures) et invite à choisir un schéma incluant V2
* `Amélioration` Les applications empaquetées ne déclarent plus les pages et les entrées d'AutoJs6 lui-même (accueil, paramètres, éditeur, centre des plugins, widgets de l'écran d'accueil, plugin Tasker, etc.), app.startActivity et les méthodes similaires ne peuvent ouvrir que la page des paramètres et la page des journaux de l'application empaquetée elle-même, et l'analyse de mise en page ne propose plus "Générer un code"
* `Amélioration` Les applications empaquetées n'incluent plus de compilateur DEX: les jar et aar du projet sont convertis en DEX à l'avance lors de l'empaquetage; pour les jar obtenus seulement à l'exécution, il faut cocher l'option "Compilation DEX à l'exécution" sur la page "Construire un APK"
* `Amélioration` Les applications empaquetées ne contiennent plus l'interface, les packs compagnons, le gestionnaire de fichiers, le centre des plugins et le code d'empaquetage et de compilation, réservés à AutoJs6, ni les bibliothèques associées, ni le code client des plugins Python, Lua, QuickJS, AutoJs4, Java et Kotlin Runtime, et sont au total plus petites d'environ 17 MB, suppression du compilateur DEX intégré comprise; lorsqu'un script utilise ces fonctions ou bibliothèques, l'erreur indique qu'elles ne sont disponibles que dans AutoJs6 (voir Documentation du projet > [Pages et classes d'AutoJs6 absentes des applications empaquetées](https://supermonster003.github.io/AutoJs6-Documentation/#/qa?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%ad%e6%b2%a1%e6%9c%89%e7%9a%84-autojs6-%e9%a1%b5%e9%9d%a2%e4%b8%8e%e7%b1%bb)) (voir Documentation du projet > [Bibliothèques absentes des applications empaquetées](https://supermonster003.github.io/AutoJs6-Documentation/#/scriptingJava?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%8d%e5%8c%85%e5%90%ab%e7%9a%84%e5%ba%93))
* `Amélioration` Dans les applications empaquetées, camera, gallery, terminal, yolo, installer, plugins.tools, ainsi que les parties des modules alarms, video et audio, de files.batchRename et de ai.agent qui nécessitent un plugin, ne sont pas disponibles: les requêtes d'état renvoient indisponible, et les autres appels lèvent une erreur de code PACKAGED_APP_UNAVAILABLE (alarms.system, video.record et audio.record restent utilisables normalement) (voir Documentation du projet > [Pages et classes d'AutoJs6 absentes des applications empaquetées](https://supermonster003.github.io/AutoJs6-Documentation/#/qa?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%ad%e6%b2%a1%e6%9c%89%e7%9a%84-autojs6-%e9%a1%b5%e9%9d%a2%e4%b8%8e%e7%b1%bb))
* `Amélioration` La case à cocher "Mode stable", sans effet, est retirée de la page de configuration du projet, et le project.json des 3 projets de mise en page (layout) des exemples de code utilise les clés canoniques (by [X-SCI-TECH](https://github.com/X-SCI-TECH)) _[`issue #598`](https://github.com/SuperMonster003/AutoJs6/issues/598)_ _[`pr #599`](https://github.com/SuperMonster003/AutoJs6/pull/599)_
* `Amélioration` La page de configuration du projet propose davantage de champs modifiables directement (type de projet, configuration de lancement, slogan de l'écran de démarrage et "Options de construction de l'APK", replié par défaut), son menu ajoute "Modifier project.json", et la page relit le fichier au retour de l'éditeur
* `Amélioration` L'enregistrement de project.json depuis la page de configuration du projet ou la page d'empaquetage conserve les clés que la page ne gère pas ainsi que leur position d'origine, et arm64 dans abis est reconnu comme arm64-v8a
* `Amélioration` Le répertoire de travail des scripts par défaut est créé automatiquement dès que l'accès au stockage est accordé, au lieu d'afficher "Le dossier n'existe pas"; sans l'autorisation, le gestionnaire de fichiers explique l'autorisation requise et propose un bouton "Accorder l'autorisation"
* `Amélioration` La boîte de dialogue "Accès aux dossiers" du gestionnaire de fichiers devient une liste d'options avec icônes, chacune avec une description de son usage et son état; les options indisponibles sont grisées avec la raison
* `Amélioration` Le menu du chemin du gestionnaire de fichiers est réorganisé: les boutons passent sur deux rangées avec des libellés plus courts, Android/data et les éléments similaires passent dans "Plus", replié par défaut, le menu reste ouvert pendant qu'une boîte de dialogue ou une page de paramètres est ouverte, et il s'affiche au bout de la barre de chemin sur les appareils à écran large
* `Amélioration` Un appui long sur un segment de la barre de chemin en haut du gestionnaire de fichiers copie le chemin complet depuis la racine jusqu'à ce segment
* `Amélioration` "Sauvegardes de modification" du gestionnaire de fichiers devient "Sauvegardes de modification privilégiée" et explique son rôle (copies enregistrées automatiquement avant une modification avec Shizuku / Root); sans autorisation, l'élément est grisé avec la raison
* `Amélioration` Ajustement des boutons de ligne du gestionnaire de fichiers: toucher un paquet d'installation, une image ou un fichier audio / vidéo affiche ses informations, l'affichage et la lecture passent par les boutons de la ligne, les lignes d'image ajoutent "Éditer", les lignes de dossier de projet ajoutent "Exécuter" et "Éditer", et les lignes de fichier n'affichent plus d'icône de plugin
* `Amélioration` Lorsqu'une action fournie par un plugin ou une opération sur une archive échoue dans le gestionnaire de fichiers, le message est désormais dans la langue de l'interface et indique la raison et la marche à suivre, au lieu d'un message d'erreur interne en anglais; lorsqu'un dossier d'une archive ne peut pas être lu, l'archive peut être rouverte directement
* `Dépendance` CircularReveal localisé version 2.0.1
* `Dépendance` commonmark-java localisé version 0.9.0
* `Dépendance` EasyWindow (for Toaster) localisé version 10.3
* `Dépendance` Toaster localisé version 12.6
* `Dépendance` Ajout de SLF4J API version 1.7.21

# v6.8.0

###### 2026/11/03 - Certaines fonctions passent par des plugins, mise à niveau avec prudence

* `Astuce` Certaines fonctions intégrées sont désormais fournies par des plugins indépendants (OCR, reconnaissance de codes-barres, OpenCV, OpenCC, pinyin, MediaInfo, terminal et documentation hors ligne du projet); installez et activez les plugins correspondants dans le centre de plugins avant utilisation
* `Astuce` Promise et une partie de la syntaxe du moteur Rhino suivent désormais la spécification ECMAScript (par exemple, les rappels de Promise s'exécutent comme des microtâches et la réaffectation d'une variable const lève une TypeError); les scripts qui dépendent de l'ancien comportement peuvent nécessiter des ajustements
* `Astuce` Le composant console et la console flottante affichent désormais les journaux du script courant; les journaux globaux sont accessibles via le composant globalconsole ou la page des journaux
* `Astuce` Le SDK cible des applications empaquetées passe de 29 à 37; l'accès au stockage partagé et au réseau local nécessite les autorisations requises par le système
* `Astuce` Pour utiliser images ou d'autres fonctions dépendant d'OpenCV dans une application empaquetée, sélectionnez le plugin OpenCV lors de l'empaquetage
* `Fonctionnalité` Assistant de configuration, pour effectuer successivement les demandes d'autorisation et l'installation des plugins lors de la première utilisation, accessible depuis le message de bienvenue de l'accueil après le premier démarrage (accès: Paramètres > Configuration > Assistant de configuration)
* `Fonctionnalité` Assistant d'installation des plugins, pour sélectionner les plugins officiels par catégorie et les installer par lots, avec installation silencieuse via le plugin 3-Setup Installer lorsque l'autorisation Shizuku/Root/Dhizuku est disponible (accès: Assistant de configuration/menu du bouton flottant de l'onglet Plugins de l'accueil/menu "+" du centre de plugins)
* `Fonctionnalité` Assistant d'autorisations, pour sélectionner les autorisations nécessaires et les demander successivement, avec les profils intégrés "Standard"/"Minimal"/"Tout" et des profils personnalisés (accès: Assistant de configuration/bouton du titre du groupe "Autorisations" dans le tiroir d'accueil)
* `Fonctionnalité` Le moteur Rhino prend en charge la syntaxe class, dont les champs, les blocs statiques, les membres privés, l'héritage de types intégrés tels que Error/Array/Map ainsi que l'extension de classes et d'interfaces Java (voir Documentation du projet > [Syntaxe des classes](https://supermonster003.github.io/AutoJs6-Documentation/#/classSyntax))
* `Fonctionnalité` Le moteur Rhino prend en charge async/await, dont les fonctions async, les fonctions fléchées async, les méthodes async, les générateurs async et for await (voir Documentation du projet > [async/await et continuations](https://supermonster003.github.io/AutoJs6-Documentation/#/asyncAwait))
* `Fonctionnalité` Plugins Node.js Runtime et Bun Runtime, pour exécuter des scripts et projets Node.js et Bun, avec accès à la plupart des capacités de script d'AutoJs6 comme l'automatisation, les images, l'interface et les fichiers
* `Fonctionnalité` Plugins Python Runtime, Lua Runtime et QuickJS Runtime, pour exécuter des scripts Python, Lua et QuickJS (JavaScript)
* `Fonctionnalité` Plugins Java Runtime et Kotlin Runtime, pour compiler et exécuter du code source Java/Kotlin (Java nécessite Android 7+, Kotlin nécessite Android 8+)
* `Fonctionnalité` Plugin TypeScript Engine, pour compiler et exécuter des fichiers et projets TypeScript, avec vérification des types et mises en page TSX en mode UI; les tâches planifiées, les raccourcis et la page des journaux peuvent aussi exécuter TypeScript
* `Fonctionnalité` Module ai, pour appeler des modèles locaux ou en ligne via des plugins fournisseurs d'IA (comme 3-Stone AI), avec sortie en flux, sessions persistantes et résultats JSON structurés (voir Exemples de code > ai)
* `Fonctionnalité` API de script ai.agent, pour démarrer et contrôler des tâches 3-Stove Agent (y compris le mode planification et les tâches en arrière-plan); les scripts peuvent aussi être enregistrés pour être appelés par l'agent (nécessite le plugin 3-Stove Agent) (voir Exemples de code > agent)
* `Fonctionnalité` Plugin MCP Server, pour accéder aux opérations de scripts, fichiers et appareil d'AutoJs6 via des clients MCP (accès: tiroir d'accueil/centre de plugins)
* `Fonctionnalité` Module compose, pour construire des interfaces, des fenêtres flottantes et des dialogues avec Jetpack Compose; l'éditeur de code peut ouvrir les interfaces dans le concepteur visuel 3-Block Compose pour les modifier (nécessite le plugin 3-Block Compose) (voir Exemples de code > 3-Block Compose)
* `Fonctionnalité` Module speech, pour la reconnaissance vocale hors ligne, la détection de mot d'activation, la synthèse vocale, la reconnaissance du locuteur et l'analyse audio (nécessite le plugin 3-Macaw Speech) (voir Exemples de code > 3-Macaw Speech)
* `Fonctionnalité` Plugin 3-Shell Terminal, pour utiliser un terminal dans l'application; les scripts peuvent gérer les sessions de terminal via l'objet global terminal (accès: tiroir d'accueil/barre d'outils du projet/menu des dossiers du gestionnaire de fichiers) (voir Exemples de code > Terminal)
* `Fonctionnalité` Module installer, pour installer, mettre à jour et désinstaller des applications, avec opérations silencieuses via Shizuku/Root/Dhizuku (nécessite le plugin 3-Setup Installer) (voir Documentation du projet > [Installateur](https://supermonster003.github.io/AutoJs6-Documentation/#/installer))
* `Fonctionnalité` Module mail, pour envoyer, recevoir et rechercher des e-mails, télécharger les pièces jointes et surveiller l'arrivée de nouveaux e-mails (nécessite le plugin 3-Stamp Mail) (voir Documentation du projet > [Courrier](https://supermonster003.github.io/AutoJs6-Documentation/#/mail))
* `Fonctionnalité` Module epub, pour lire le contenu des livres électroniques et ouvrir le lecteur (nécessite le plugin 3-Folio EPUB) (voir Documentation du projet > [Livres électroniques](https://supermonster003.github.io/AutoJs6-Documentation/#/epub))
* `Fonctionnalité` Module gallery, pour choisir, afficher, modifier et convertir des images (nécessite le plugin 3-Maple Image) (voir Documentation du projet > [Galerie](https://supermonster003.github.io/AutoJs6-Documentation/#/gallery))
* `Fonctionnalité` Objet global imgui, pour construire des fenêtres flottantes et des interfaces plein écran avec Dear ImGui (nécessite le plugin ImGui)
* `Fonctionnalité` Module yolo, pour la détection d'objets via le plugin YOLO (voir Documentation du projet > [YOLO](https://supermonster003.github.io/AutoJs6-Documentation/#/yolo))
* `Fonctionnalité` Méthode files.batchRename, pour renommer des fichiers par lots selon des règles comme rechercher et remplacer, expressions régulières, compteurs et dates, avec aperçu et annulation (nécessite le plugin Batch Rename) (voir Documentation du projet > [Fichiers](https://supermonster003.github.io/AutoJs6-Documentation/#/files))
* `Fonctionnalité` Module plugins.tools, pour lister et appeler les outils fournis par les plugins (nécessite un plugin qui fournit des outils) (voir Documentation du projet > [Plugins](https://supermonster003.github.io/AutoJs6-Documentation/#/plugins))
* `Fonctionnalité` Méthodes images.quantize/quantizeToFile et option de quantification de images.save et des méthodes associées, pour compresser des images PNG (nécessite le plugin Image Quantization)
* `Fonctionnalité` Module flow et méthode globale waitAsync, pour enchaîner attentes et opérations, avec branches, boucles, délais d'expiration, nouvelles tentatives et annulation (voir Documentation du projet > [Flux](https://supermonster003.github.io/AutoJs6-Documentation/#/flow))
* `Fonctionnalité` Méthodes d'automatisation comme smartClick/scrollUntil/typeInto/launchAndWait et méthodes d'attente comme waitForIdle/waitForToast, pour cliquer sur des widgets, faire défiler jusqu'à trouver, saisir du texte et changer d'application (avec prise en charge des chaînes Flow)
* `Fonctionnalité` La méthode select prend en charge la syntaxe de sélecteur en chaîne, combinant attributs, expressions régulières et conditions booléennes
* `Fonctionnalité` Méthodes comme isStale/waitUntilGone/toJSON/first/last/clickEach pour UiObject et les collections de widgets, pour attendre l'état des noeuds, sérialiser et agir widget par widget
* `Fonctionnalité` Méthodes auto.findWindows/explain/dump, pour obtenir des fenêtres selon des conditions, diagnostiquer les sélecteurs et exporter les arbres de noeuds
* `Fonctionnalité` Méthodes shell.spawn/shizuku.spawn, pour exécuter des commandes en tant que processus et lire leur sortie en temps réel, avec écriture d'entrée, pseudo-terminaux et arrêt des processus (l'option adb et shizuku.spawn nécessitent Shizuku, l'option root nécessite l'accès Root)
* `Fonctionnalité` Le constructeur Shell prend en charge l'objet d'options { cmd, root, adb, pty, env, cwd }, avec de nouvelles méthodes comme $shell.setDefaultOptions/checkAccess (compatible avec Auto.js Pro)
* `Fonctionnalité` Module settings, pour lire, modifier et exporter par catégorie les paramètres de l'application (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (voir Documentation du projet > [Paramètres](https://supermonster003.github.io/AutoJs6-Documentation/#/settings))
* `Fonctionnalité` Module work_manager, pour gérer les tâches planifiées et de diffusion (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (voir Documentation du projet > [Work Manager](https://supermonster003.github.io/AutoJs6-Documentation/#/workManager))
* `Fonctionnalité` Module power_manager, pour consulter et demander l'exemption d'optimisation de la batterie (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (voir Documentation du projet > [Power Manager](https://supermonster003.github.io/AutoJs6-Documentation/#/powerManager))
* `Fonctionnalité` Module memory, pour lire dans les scripts les diagnostics mémoire d'AutoJs6, comme les instantanés de mémoire, les environnements d'exécution de scripts non récupérés et les vidages de tas hprof (voir Documentation du projet > [Mémoire](https://supermonster003.github.io/AutoJs6-Documentation/#/memory)) _[`issue #452`](https://github.com/SuperMonster003/AutoJs6/issues/452)_
* `Fonctionnalité` Module tts, pour la synthèse vocale (voir Documentation du projet > [Synthèse vocale](https://supermonster003.github.io/AutoJs6-Documentation/#/tts))
* `Fonctionnalité` Objet global pangu, pour traiter et vérifier l'espacement des textes mêlant chinois et écritures occidentales (voir Documentation du projet > [Espacement du texte](https://supermonster003.github.io/AutoJs6-Documentation/#/pangu))
* `Fonctionnalité` Méthodes comme distance/blend/contrast/harmony et objet colors.theme pour le module colors, pour les calculs de couleur, la génération de palettes, la conversion vers les espaces colorimétriques OKLab/OKLCH et la modification de la couleur du thème de l'application (voir Exemples de code > Images et couleurs)
* `Fonctionnalité` Méthodes images.countPointsByColor/getMeanColor, pour compter les pixels correspondant à une couleur et obtenir la couleur moyenne
* `Fonctionnalité` Méthode device.getMarketName et propriété device.pageSize (getter), pour obtenir le nom commercial de l'appareil et la taille de page mémoire du système _[`issue #513`](https://github.com/SuperMonster003/AutoJs6/issues/513)_
* `Fonctionnalité` Méthodes console.setTimeVisible/setTimeFormat/setColorful/setAvoidStatusBar/setInputVisible et options correspondantes de console.build
* `Fonctionnalité` Méthodes runtime.loadAar/loadJarWithR8, pour charger dynamiquement des fichiers AAR et charger des fichiers JAR via le plugin R8 Compiler (ce dernier est expérimental)
* `Fonctionnalité` Les mises en page UI prennent en charge les ressources du répertoire res du projet, comme les chaînes, couleurs, styles et images, en choisissant les répertoires à qualificateurs selon le mode nuit, la langue, l'orientation de l'écran, etc. (voir Documentation du projet > [Interface utilisateur](https://supermonster003.github.io/AutoJs6-Documentation/#/ui))
* `Fonctionnalité` Les mises en page XML Android natives prennent en charge davantage d'attributs de widgets, les mises en page ConstraintLayout/CoordinatorLayout et les composants Material (voir Documentation du projet > [Attributs XML Android](https://supermonster003.github.io/AutoJs6-Documentation/#/uiAndroidAttributes))
* `Fonctionnalité` Méthode ui.useAndroidLayout, pour activer les composants de mise en page Android natifs
* `Fonctionnalité` Composant globalconsole en mode UI, pour afficher les journaux globaux; les composants console permettent de configurer le titre, le style et la barre de saisie
* `Fonctionnalité` Les écouteurs d'événements du mode UI prennent en charge la suspension de coroutines (comme dialogs.confirm(...).await()), ce qui nécessite d'activer la fonctionnalité continuation dans le projet de script (voir Documentation du projet > [Continuations](https://supermonster003.github.io/AutoJs6-Documentation/#/continuation))
* `Fonctionnalité` Les rappels de base de données du module sqlite prennent en charge la méthode onDowngrade, pour gérer la rétrogradation de version de la base de données (voir Documentation du projet > [SQLite](https://supermonster003.github.io/AutoJs6-Documentation/#/sqlite))
* `Fonctionnalité` Page "Gérer les paramètres d'AutoJs6", pour exporter/importer les paramètres par catégorie, restaurer les valeurs par défaut et annuler la dernière opération, avec chiffrement des identifiants et sauvegardes automatiques (accès: Paramètres > Configuration > Gérer les paramètres d'AutoJs6)
* `Fonctionnalité` Sauvegarde des raccourcis, pour archiver automatiquement les raccourcis de l'écran d'accueil, avec export/import et restauration par lots (accès: Paramètres > Configuration > Sauvegarde des raccourcis)
* `Fonctionnalité` Gestionnaire du service d'accessibilité, permettant le démarrage/l'arrêt, le nettoyage du cache, l'autodiagnostic, la surveillance des événements et la copie des informations de diagnostic (accès: entrée du service d'accessibilité du tiroir d'accueil)
* `Fonctionnalité` Le gestionnaire de fichiers prend en charge la sélection multiple et la copie/le déplacement/la suppression par lots, avec une nouvelle barre de chemin pour remonter aux dossiers parents, revenir en arrière/avancer et passer à la carte SD
* `Fonctionnalité` Le gestionnaire de fichiers permet de parcourir des dossiers restreints et d'en modifier les fichiers via Shizuku ou Root (nécessite l'autorisation correspondante; les emplacements accessibles dépendent du système)
* `Fonctionnalité` Option "Exécution flottante" dans le menu des scripts du gestionnaire de fichiers, pour exécuter/arrêter les scripts, modifier les fichiers et consulter les journaux via une barre d'outils flottante
* `Fonctionnalité` Le gestionnaire de fichiers permet de parcourir des archives, prévisualiser des fichiers Markdown/HTML, afficher des images, lire de l'audio/de la vidéo et ouvrir des livres électroniques via les plugins correspondants
* `Fonctionnalité` Le gestionnaire de fichiers permet d'afficher les informations et le manifeste des paquets d'installation comme APK/APKS/XAPK/AAB
* `Fonctionnalité` Le gestionnaire de fichiers permet de renommer par lots fichiers et dossiers via le plugin Batch Rename, avec aperçu des nouveaux noms, annulation et historique des renommages (accès: barre d'outils de sélection multiple/menu des dossiers/menu "Plus" du dialogue de renommage)
* `Fonctionnalité` Options "Exécuter avec AutoJs4" et "Exécuter avec AutoJs4 et comparer" dans le menu des scripts du gestionnaire de fichiers, pour exécuter des scripts avec le moteur AutoJs4 et comparer les résultats (nécessite le plugin AutoJs4 Runtime)
* `Fonctionnalité` L'éditeur de code prend en charge l'éditeur Ace via le plugin Ace Editor, avec complétion de code, indications de paramètres, documentation au survol, diagnostics et panneau de raccourcis, le moteur de l'éditeur se choisissant dans les paramètres
* `Fonctionnalité` L'éditeur de code permet de prévisualiser la mise en page des scripts en mode ui dans l'éditeur, et toucher un widget dans l'aperçu mène au code source correspondant (accès: interrupteur "Aperçu" de la barre d'outils)
* `Fonctionnalité` Panneau de journaux inférieur dans l'éditeur de code, avec démarrage/arrêt des scripts et accès au code source des cadres de pile (by [M17764017422](https://github.com/M17764017422)) _[`pr #502`](https://github.com/SuperMonster003/AutoJs6/pull/502)_
* `Fonctionnalité` L'éditeur de code prend en charge une page de paramètres dédiée, le mode plein écran immersif et la conversion d'encodage des fichiers, avec une barre d'informations affichant la position du curseur et l'encodage
* `Fonctionnalité` L'analyse de mise en page ajoute une barre de recherche et "Copier comme sélecteur", permet d'enregistrer les arbres de noeuds pour une analyse hors ligne, et "Générer le code" prend en charge davantage de modes d'attente, d'actions et le style Flow
* `Fonctionnalité` Les couleurs du thème prennent en charge des bibliothèques de couleurs personnalisées, qui peuvent être créées, clonées, importées/exportées et modifiées
* `Fonctionnalité` Bibliothèques de couleurs intelligentes, pour changer automatiquement la couleur du thème selon des états comme le mode nuit, le moment de la journée, le lever/coucher du soleil et le niveau de batterie, avec des préréglages intégrés comme "Suivre le fond d'écran"
* `Fonctionnalité` L'historique des versions prend en charge les aperçus, la comparaison des différences, les instantanés manuels et l'épinglage de versions, et la corbeille prend en charge la restauration par lots et l'aperçu du contenu, les deux avec des politiques de conservation configurables
* `Fonctionnalité` Tâches planifiées mensuelles/annuelles/avec compte à rebours et conditions de fin de répétition _[`issue #294`](https://github.com/SuperMonster003/AutoJs6/issues/294)_ _[`issue #537`](https://github.com/SuperMonster003/AutoJs6/issues/537)_
* `Fonctionnalité` Les dossiers de projet permettent de créer des tâches planifiées et des tâches de diffusion, et les tâches de diffusion ajoutent le type "À l'arrivée d'un e-mail" (nécessite le plugin 3-Stamp Mail)
* `Fonctionnalité` Outil "Prélever une couleur à l'écran" dans le tiroir d'accueil (nécessite le plugin 3-Color Picker)
* `Fonctionnalité` Page "Diagnostic mémoire" dans les options pour les développeurs, pour afficher l'utilisation de la mémoire et les scripts terminés mais non récupérés, avec export de vidages de tas hprof (accès: Options pour les développeurs > Diagnostic mémoire)
* `Fonctionnalité` Les options pour les développeurs permettent d'afficher les enregistrements de fin de processus (Android 11+), avec un interrupteur "Autoriser les scripts Node.js à utiliser Inspector" pour déboguer les scripts Node.js avec des points d'arrêt
* `Fonctionnalité` Page de gestion des modèles de génération de code, avec import local, téléchargement à la demande, gestion de plusieurs versions et mise à jour des modèles officiels (accès: Paramètres > Service d'accessibilité > Modèles de génération de code)
* `Fonctionnalité` Les applications empaquetées prennent en charge les projets et scripts Node.js, qui nécessitent le plugin Node.js Runtime à l'exécution
* `Fonctionnalité` Les applications empaquetées prennent en charge la compilation des projets TypeScript à la construction, avec chiffrement facultatif du résultat compilé
* `Fonctionnalité` La configuration des applications empaquetées permet d'afficher ou masquer les journaux et de définir les raccourcis du lanceur _[`issue #550`](https://github.com/SuperMonster003/AutoJs6/issues/550)_
* `Fonctionnalité` Connexion au plugin VSCode par code QR, confirmation d'appariement et découverte sur le réseau local (nécessite le plugin VSCode 1.1.0+)
* `Fonctionnalité` Gestion de fichiers à distance et exécution de scripts sur l'appareil depuis le plugin VSCode (nécessite le plugin VSCode 1.1.0+)
* `Fonctionnalité` Gestionnaire de connexions pour les modes client et serveur, avec reconnexion automatique après une déconnexion inattendue en mode client
* `Correction` La mémoire n'était pas libérée après la fin des scripts ou la fermeture de certaines pages, et son utilisation augmentait à chaque exécution (par exemple pour les scripts utilisant threads.start, des minuteurs, WebSocket, des widgets webview ou runtime.loadDex) _[`issue #548`](https://github.com/SuperMonster003/AutoJs6/issues/548)_
* `Correction` AutoJs6 et les applications empaquetées plantaient au démarrage, ou ne pouvaient pas ouvrir des données comme l'historique des versions et la corbeille, en présence de données écrites par une version plus récente (par exemple après l'installation d'une version antérieure)
* `Correction` Sous Android 14+, la demande d'autorisation de capture d'écran pouvait faire planter l'application à cause d'un échec de démarrage du service au premier plan _[`issue #516`](https://github.com/SuperMonster003/AutoJs6/issues/516)_
* `Correction` images.captureScreen levait une SecurityException sous Android 14+ après une rotation de l'écran ou lorsque l'image restait figée
* `Correction` Des appels OCR répétés depuis plusieurs threads ou fichiers pouvaient demander plusieurs fois l'autorisation de capture d'écran _[`issue #551`](https://github.com/SuperMonster003/AutoJs6/issues/551)_
* `Correction` Le service du plugin Paddle OCR ne se rétablissait pas après une déconnexion et ne se réveillait pas automatiquement lorsqu'il n'était pas en cours d'exécution _[`issue #515`](https://github.com/SuperMonster003/AutoJs6/issues/515)_ _[`issue #525`](https://github.com/SuperMonster003/AutoJs6/issues/525)_ _[`issue #517`](https://github.com/SuperMonster003/AutoJs6/issues/517)_
* `Correction` Sur certains systèmes (comme ColorOS), les plugins qui n'étaient pas en cours d'exécution ne pouvaient pas être connectés et devaient être activés manuellement dans le centre de plugins
* `Correction` Les applications empaquetées pouvaient planter en utilisant successivement Paddle OCR et Rapid OCR, et l'OCR était indisponible lorsque plusieurs versions du plugin Paddle OCR étaient sélectionnées
* `Correction` Les méthodes app.isInstalled/kill et similaires ne traitaient pas correctement les paramètres de nom de package _[`issue #495`](https://github.com/SuperMonster003/AutoJs6/issues/495)_
* `Correction` Le résultat de sélection multiple de dialogs.multiChoice était converti à tort en chaîne _[`issue #518`](https://github.com/SuperMonster003/AutoJs6/issues/518)_
* `Correction` Les déclarations const dans le corps d'une boucle n'étaient pas réaffectées à chaque itération (par exemple, `const item = list[i]` dans une boucle for/while gardait toujours la première valeur)
* `Correction` Comportements incorrects des portées, de la conversion des arguments et de certaines méthodes intégrées (comme Object.fromEntries et Object.defineProperty) du moteur Rhino _[`Rhino #2518`](https://github.com/mozilla/rhino/issues/2518)_
* `Correction` Les expressions régulières utilisant des échappements de propriétés Unicode levaient des exceptions sous Android 7.x
* `Correction` runtime.loadJar ne pouvait pas charger les fichiers class compilés par des versions plus récentes de Java, et runtime.loadDex/loadJar pouvaient échouer sous Android 7.x
* `Correction` await dans les coroutines ne levait pas d'erreur en cas de rejet, les scripts étaient arrêtés lors d'une nouvelle suspension après reprise, et la méthode wait de Promise bloquait indéfiniment le thread du script
* `Correction` L'appel des méthodes liées à shell pouvait se figer sur les appareils sans accès Root
* `Correction` L'application pouvait planter lorsqu'un dialogue de script se fermait à la fin de son thread, ou lorsqu'un script était arrêté pendant qu'un thread enfant traitait encore des images
* `Correction` Les scripts ne se terminaient parfois pas automatiquement après la fin de leurs threads enfants ou minuteurs, et des erreurs survenaient parfois à l'arrêt de scripts avec des minuteurs setInterval
* `Correction` ui.run, threads.disposable, les dialogues bloquants, les gestes et méthodes similaires retournaient parfois trop tôt ou bloquaient indéfiniment en attendant les résultats d'autres threads
* `Correction` Les réglages de position et de taille de la console flottante dépendaient de l'ordre des appels, et le glissement de sa barre de titre pouvait cesser de fonctionner
* `Correction` console.log et méthodes similaires affichaient les chaînes contenues dans les objets ou tableaux sans apostrophes, contrairement au format d'Auto.js 4
* `Correction` L'option insecure des requêtes http pouvait faire ignorer la validation des certificats aux requêtes suivantes, et la configuration de sécurité réseau pouvait bloquer de manière inattendue les requêtes HTTP des versions publiées
* `Correction` La lecture du corps de la réponse dans les rappels then des Promise renvoyées par http.getAsync et méthodes similaires levait une NetworkOnMainThreadException
* `Correction` Le sélecteur de fichiers des widgets WebView en mode UI ne pouvait pas s'ouvrir
* `Correction` Les expressions des modèles d'éléments des widgets list/grid en mode UI ne pouvaient pas accéder à l'élément courant, laissant les éléments de la liste vides
* `Correction` Des attributs comme l'alignement RelativeLayout, paddingHorizontal/paddingVertical et scrollbars étaient sans effet ou faisaient échouer le chargement de la mise en page, et les scripts UI pouvaient se fermer de manière inattendue en écran partagé
* `Correction` Les arguments d'expression régulière des sélecteurs, les sélecteurs contains et les limites du nombre de résultats fonctionnaient mal, et les exceptions levées par les méthodes de sélecteur globales ne pouvaient pas être interceptées avec try/catch
* `Correction` UiObject#child/parent et méthodes similaires pouvaient entrer en récursion infinie, UiObject#clickBounds pouvait terminer de manière inattendue la boucle d'événements du script, et la recherche de widgets pouvait attendre indéfiniment avec findOnUiThread activé
* `Correction` Après le redémarrage du service d'accessibilité, les requêtes de sélecteur renvoyaient des résultats vides et les rappels d'événements cessaient de fonctionner, et l'état ainsi que le démarrage/l'arrêt du service ne correspondaient pas à l'interrupteur du tiroir d'accueil
* `Correction` Le service d'accessibilité pouvait être interrompu de manière inattendue lors d'opérations consécutives comme back _[`issue #527`](https://github.com/SuperMonster003/AutoJs6/issues/527)_
* `Correction` Les actions globales d'automator pouvaient lever une NullPointerException au premier appel, et les coordonnées verticales des gestes étaient mal mises à l'échelle
* `Correction` L'observateur de notifications signalait les notifications système comme des toasts et manquait des événements de notification
* `Correction` currentPackage/currentActivity pouvaient renvoyer le paquet et l'Activity d'une fenêtre déjà fermée (comme l'interface système ou le lanceur) (by [DeanTMaxim](https://github.com/DeanTMaxim)) _[`issue #570`](https://github.com/SuperMonster003/AutoJs6/issues/570)_ _[`pr #571`](https://github.com/SuperMonster003/AutoJs6/pull/571)_
* `Correction` Certaines méthodes de images pouvaient recycler les images trop tôt, provoquer des fuites de mémoire native ou faire planter l'application avec des arguments non valides
* `Correction` Résultats de correspondance, précision des coordonnées et tri incorrects de images.findImage/matchTemplate/matchFeatures, et résultats erronés de images.invert/clip et méthodes similaires
* `Correction` L'algorithme hs de colors.isSimilar/images.detectColor renvoyait des résultats erronés, et colors.rgb/rgba ne traitaient pas correctement les composantes décimales ou en pourcentage
* `Correction` L'exécution de scripts via des URI externes, en arrière-plan ou depuis Tasker perdait le chemin ou l'extension d'origine, ou échouait _[`issue #545`](https://github.com/SuperMonster003/AutoJs6/issues/545)_ _[`issue #501`](https://github.com/SuperMonster003/AutoJs6/issues/501)_
* `Correction` Les scripts lancés par des intents avec des chemins /sdcard étaient introuvables sur les appareils sans lien /sdcard (comme Fire OS) (by [djbclark](https://github.com/djbclark)) _[`pr #558`](https://github.com/SuperMonster003/AutoJs6/pull/558)_
* `Correction` Les fichiers auto lancés depuis le gestionnaire de fichiers, les tâches planifiées ou des intents externes étaient exécutés comme des scripts JavaScript
* `Correction` Les projets de script ne s'exécutaient pas depuis l'entrée indiquée dans project.json, et les scripts avec BOM n'étaient pas lus avec leur encodage réel
* `Correction` L'importation depuis des URI externes pouvait écrire hors du dossier cible ou écraser des fichiers de même nom à cause d'un traitement incorrect des noms de fichiers
* `Correction` Le gestionnaire de fichiers affichait les échecs de lecture comme des dossiers vides, clignotait ou réinitialisait la position de défilement au retour sur une page, et laissait des éléments surlignés en gris
* `Correction` La restauration depuis l'historique des versions ou la corbeille pouvait perdre le contenu existant, l'historique des versions ne suivait pas les fichiers déplacés, et les deux étaient inaccessibles dans les environnements multi-utilisateurs
* `Correction` L'éditeur de code pouvait perdre le curseur, la sélection ou le contenu non enregistré après la recréation de la page, et le clavier virtuel masquait la zone de contenu
* `Correction` Les contrôles du tiroir d'accueil étaient tronqués sur les écrans étroits, et l'application pouvait planter à la fermeture de l'accueil ou lors de touchers à plusieurs doigts
* `Correction` Une valeur enregistrée non valide de "Garder l'écran allumé lorsqu'il est au premier plan" dans le tiroir d'accueil pouvait faire planter l'accueil (by [djbclark](https://github.com/djbclark)) _[`pr #557`](https://github.com/SuperMonster003/AutoJs6/pull/557)_
* `Correction` Nom de paquet et informations d'Activity incorrects pour l'application récente dans le menu du bouton flottant _[`issue #529`](https://github.com/SuperMonster003/AutoJs6/issues/529)_
* `Correction` Le dialogue "Exécuter un script" du bouton flottant pouvait ne pas être restauré après réduction (correction expérimentale) _[`issue #500`](https://github.com/SuperMonster003/AutoJs6/issues/500)_
* `Correction` Lors de l'actualisation, le centre de plugins pouvait perdre des plugins installés, afficher une liste vide ou installer une mauvaise variante (comme choisir des paquets x86_64 sur des appareils x86)
* `Correction` Les plugins ne pouvaient pas être activés après une autorisation ou un échec temporaire de connexion, et le plugin Offline Docs ne pouvait plus être réactivé après sa désactivation
* `Correction` Les fonctions liées à Shizuku signalaient que le service Shizuku était indisponible lors de la première utilisation après la mise à jour d'AutoJs6
* `Correction` Les commandes lancées via Shizuku (comme l'écoute des touches de volume) continuaient de s'exécuter en arrière-plan et s'accumulaient après l'arrêt forcé d'AutoJs6 _[`issue #474`](https://github.com/SuperMonster003/AutoJs6/issues/474)_
* `Correction` RootAutomator ne pouvait pas être créé avec le seul accès Shizuku, et le processus d'écoute des événements d'entrée ne se terminait pas à la fin de l'enregistrement d'un script
* `Correction` L'interrupteur "Contrôler l'exécution des scripts avec la touche 'Volume +'" des paramètres nécessitait de redémarrer l'application pour prendre effet
* `Correction` L'annulation de l'empaquetage d'un APK signalait un échec de construction, et la vérification du certificat de signature ainsi que la détection des signatures sous Android 9-11 fonctionnaient mal
* `Correction` Les applications empaquetées sans composants d'exécution pouvaient planter faute de bibliothèques natives shell, et les scripts UI empaquetés affichaient parfois une page blanche puis se fermaient au démarrage
* `Correction` La confirmation de l'installation ne pouvait pas être poursuivie lors de l'installation d'APK en arrière-plan
* `Correction` Les fichiers supprimés restaient sur l'appareil lors de l'enregistrement de projets depuis le plugin VSCode _[`vscode-ext issue #29`](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension/issues/29)_
* `Correction` Le traitement des journaux pouvait épuiser la mémoire à la réception d'une archive de projet par le plugin VSCode _[`issue #523`](https://github.com/SuperMonster003/AutoJs6/issues/523)_
* `Correction` Des connexions obsolètes du plugin VSCode bloquaient l'envoi des journaux, de sorte que les nouvelles connexions ne recevaient pas les journaux _[`issue #385`](https://github.com/SuperMonster003/AutoJs6/issues/385)_
* `Correction` La recherche de mises à jour ne choisissait pas les paquets d'installation selon la priorité des ABI de l'appareil
* `Correction` Conversion incorrecte des coordonnées d'écran (cXy/cYx/setScaleBases), et device.width/height inversés sur les appareils dont l'orientation naturelle est en paysage
* `Correction` Les wake locks de device.keepAwake/keepScreenOn/keepScreenDim sans délai d'expiration n'étaient pas libérés à la fin des scripts
* `Correction` Les chemins des dépendances de modules, du SDK et des modèles d'empaquetage étaient mal résolus lors de la construction du projet avec IntelliJ IDEA/Gradle
* `Amélioration` Initialisation différée des composants non essentiels pour accélérer le démarrage de l'application
* `Amélioration` Les dialogues d'autorisation ne s'ouvrent plus automatiquement au démarrage; l'absence d'autorisation de gestion de tous les fichiers est signalée sur l'accueil avec accès direct à son octroi
* `Amélioration` Adaptation de l'application et des applications empaquetées à Android 17 et aux appareils à pages mémoire de 16 KB
* `Amélioration` Allègement des dépendances, des ressources linguistiques et des ressources d'images du paquet d'installation pour réduire sa taille
* `Amélioration` Meilleur affichage multilingue de l'interface, des messages d'exception et des messages d'erreur du moteur
* `Amélioration` La recherche de mises à jour obtient les informations de version et de paquet d'installation via l'API REST de GitHub
* `Amélioration` L'application intègre l'historique des versions en chinois simplifié et en anglais; les autres langues sont récupérées en ligne et mises en cache
* `Amélioration` Documentation hors ligne du projet transformée en plugin (Offline Docs), installable et mise à jour indépendamment
* `Amélioration` Modèle d'empaquetage transformé en plugin (APK Builder Template), avec vérification de la compatibilité du modèle lors de l'empaquetage
* `Amélioration` Fonctions ML Kit OCR/ML Kit Barcode/Rapid OCR/OpenCV/Image Quantization déplacées vers des plugins
* `Amélioration` Fonctions OpenCC/Pinyin/Pinyin4j/MediaInfo déplacées vers des plugins
* `Amélioration` L'installation des APK utilise désormais le dialogue d'installation du plugin 3-Setup Installer, avec repli sur l'installateur système si le plugin est indisponible; les conteneurs d'APK fractionnés comme APKS/XAPK nécessitent le plugin
* `Amélioration` Amélioration de l'installation et des mises à jour en ligne, du choix des variantes, du tri, des paramètres des plugins et de l'historique des versions dans le centre de plugins, avec un chargement et une actualisation de la liste plus fluides
* `Amélioration` Les plugins officiels sont activés par défaut après installation et suivent la couleur du thème, le mode nuit et la langue d'AutoJs6
* `Amélioration` Le centre de plugins épingle temporairement en haut les plugins nouvellement installés et les marque "Nouvellement installé" ou "Échec de l'activation"
* `Amélioration` Le menu du bouton flottant de l'onglet Plugins de l'accueil affiche d'abord l'assistant d'installation et les bibliothèques de plugins, et un appui long sur le bouton flottant ouvre le centre de plugins
* `Amélioration` Synchronisation du moteur Rhino avec l'amont, avec de nouvelles fonctionnalités comme new.target et la conversion Base64/Hex de Uint8Array, un démarrage des scripts plus rapide et une meilleure compatibilité
* `Amélioration` La déstructuration, la décomposition, le chaînage optionnel, Proxy/Reflect, BigInt et les déclarations de fonctions de bloc du moteur Rhino suivent désormais la spécification ECMAScript
* `Amélioration` La Promise globale est désormais l'implémentation intégrée de Rhino, avec les nouvelles méthodes Promise.any/withResolvers/try, et les rejets non gérés sont signalés comme erreurs dans la console
* `Amélioration` Suppression des copies intégrées des classes de compatibilité com.stardust; les noms de classes référencés avec le préfixe com.stardust correspondent désormais aux implémentations AutoJs6 de même nom (voir Documentation du projet > [Environnement AutoJs4](https://supermonster003.github.io/AutoJs6-Documentation/#/autojs4Runtime))
* `Amélioration` La journalisation dans des fichiers utilise désormais une implémentation intégrée, conservant les options documentées et les formats PatternLayout courants; les autres API Log4j ne sont plus disponibles
* `Amélioration` ocr choisit par défaut automatiquement les moteurs installés dans l'ordre ML Kit/Paddle/Rapid, et le moteur Paddle permet de choisir les plugins par langue (profile) ainsi que l'option useCls de classification de l'orientation du texte
* `Amélioration` Les modules pinyin/pinyin4j/opencc prennent en charge les dictionnaires de prononciation personnalisés, plusieurs systèmes de romanisation, la conversion par lots et la conversion en chaîne
* `Amélioration` images.matchTemplate/matchFeatures et méthodes associées prennent en charge davantage d'arguments, et la recherche de couleurs multipoints, la correspondance de modèles et la correspondance de caractéristiques sont plus rapides et plus précises
* `Amélioration` images.captureScreen actualise les images à temps lorsque l'écran est figé, et images.requestScreenCapture ne demande que le partage de l'écran entier, afin que les captures correspondent aux coordonnées de l'écran sous Android 14+
* `Amélioration` runtime.loadJar prend en charge le chargement de fichiers JAR via le plugin DEX Compiler (expérimental, désactivé par défaut)
* `Amélioration` La méthode KeyCode améliore la compatibilité des arguments et permet d'envoyer des codes de touche avec l'accès Shizuku _[`issue #492`](https://github.com/SuperMonster003/AutoJs6/issues/492)_
* `Amélioration` La fonction shell prend en charge l'option adb, pour exécuter des commandes via Shizuku (compatible avec Auto.js Pro)
* `Amélioration` Le service d'accessibilité peut être activé automatiquement via Shizuku
* `Amélioration` device.getAndroidId prend en charge l'argument useSystemId, pour obtenir la valeur système via Shizuku/Root sous Android 8.0+
* `Amélioration` Rétablissement des méthodes console.rawInput/input, pour lire du texte ou évaluer des expressions via la barre de saisie de la console
* `Amélioration` Menu d'actions unifié de la console flottante, pour redimensionner et configurer l'heure, la coloration, la taille de police et l'opacité
* `Amélioration` media.playMusic prend en charge la lecture au premier plan, le focus audio et les commandes dans la barre de notifications
* `Amélioration` Les attributs qui ne peuvent pas être appliqués dans les mises en page XML Android natives sont désormais ignorés avec un avertissement dans la console au lieu de faire échouer toute la mise en page
* `Amélioration` Unification des couleurs du thème et de la disposition des menus de l'éditeur de code, affichage plus rapide à l'ouverture des fichiers, et le bouton d'exécution devient un bouton d'arrêt après le lancement d'un script
* `Amélioration` Unification de l'aperçu des fichiers et des entrées d'actions des plugins dans le gestionnaire de fichiers, avec conservation de la position de défilement lors de l'actualisation de la liste
* `Amélioration` L'historique des versions évite les instantanés en double, et la restauration depuis la corbeille vers un nouveau chemin déplace aussi l'historique des versions
* `Amélioration` La vue hiérarchique de l'analyse de mise en page prend en charge les résumés d'attributs, la mise en évidence du parent et la sélection des widgets parents niveau par niveau
* `Amélioration` Le groupe "Se connecter à l'ordinateur" du tiroir d'accueil est renommé "Connexion à distance"
* `Amélioration` Le bouton flottant et les fenêtres associées suivent la langue et le mode nuit de l'application
* `Amélioration` Les arrière-plans de fenêtre clair et sombre de la bibliothèque de couleurs par défaut sont fusionnés en un seul élément "Couleur d'arrière-plan", avec suivi ou inversion automatiques au choix, en conservant le choix fait avant la mise à niveau
* `Amélioration` Détection de battements de coeur et vérification de la longueur des données pour les connexions du plugin VSCode _[`issue #333`](https://github.com/SuperMonster003/AutoJs6/issues/333)_ _[`issue #523`](https://github.com/SuperMonster003/AutoJs6/issues/523)_
* `Amélioration` Les fichiers enregistrés depuis le plugin VSCode peuvent conserver leur arborescence relative dans le répertoire de travail _[`vscode-ext issue #37`](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension/issues/37)_
* `Amélioration` Ajout d'exemples de code pour 3-Block Compose, la voix, les flux d'automatisation, l'interaction avec la console et les opérations sur les livres électroniques
* `Amélioration` Les constructions Gradle déterminent dynamiquement les versions compatibles de Kotlin/KSP/AGP/R8, et les données de compatibilité des plateformes sont déplacées vers le projet AutoJs6-Gradle-Platform-Versions
* `Dépendance` Intégration en module de Android AXML
* `Dépendance` Intégration en module de Android ARSC Editor
* `Dépendance` Intégration en module de APK Signer
* `Dépendance` Intégration en module de APK Verifier
* `Dépendance` Intégration en module de ARSCLib version 1.3.8
* `Dépendance` Intégration en module de Image Quantization version 2.17.0
* `Dépendance` Intégration en module de OpenCV version 4.8.0
* `Dépendance` Ajout de juniversalchardet version 2.0.4
* `Dépendance` Ajout de AndroidX AsyncLayoutInflater version 1.1.0
* `Dépendance` Ajout de AndroidX Test Ext JUnit version 1.3.0
* `Dépendance` Ajout de ZXing Android Embedded version 4.3.0
* `Dépendance` Ajout de Android Hidden API Bypass version 6.1
* `Dépendance` Ajout de NDK version 28.2.13676358 et de CMake version 3.22.1
* `Dépendance` Remplacement de Desugar JDK Libs version 2.1.5 par Desugar JDK Libs NIO version 2.1.5
* `Dépendance` Mise à niveau de Android SDK version 36 -> 37
* `Dépendance` Mise à niveau de Gradle 9 version 9.4.0 -> 9.7.1
* `Dépendance` Mise à niveau de AndroidX Lifecycle version 2.6.2 -> 2.9.4
* `Dépendance` Mise à niveau de AndroidX SavedState version 1.2.1 -> 1.3.2
* `Dépendance` Mise à niveau de AndroidX Emoji2 version 1.3.0 -> 1.4.0
* `Dépendance` Mise à niveau de AndroidX Window version 1.0.0 -> 1.5.0
* `Dépendance` Mise à niveau de Rhino 2.0.0-SNAPSHOT (instantané amont 2025/12/22 -> 2026/10/31)
* `Dépendance` Suppression de Android Annotations version 4.8.0
* `Dépendance` Suppression de Android dx version 1.14
* `Dépendance` Suppression de AndroidX AppCompat (Legacy) version 1.0.2
* `Dépendance` Suppression de AndroidX MultiDex version 2.0.1
* `Dépendance` Suppression de Apache Commons Lang3 version 3.18.0
* `Dépendance` Suppression de APK Parser (module local)
* `Dépendance` Suppression de Commons IO version 2.8.0
* `Dépendance` Suppression de Flexmark Java HTML to Markdown version 0.64.8
* `Dépendance` Suppression de GitHub API version 1.306
* `Dépendance` Suppression de Glide KSP version 5.0.5
* `Dépendance` Suppression de ICU4J version 77.1
* `Dépendance` Suppression de Jackson DataBind version 2.13.4.2
* `Dépendance` Suppression de Jaredrummler Android Device Names version 2.1.1
* `Dépendance` Suppression de JavaMail for Android (bibliothèque locale)
* `Dépendance` Suppression de JCIP Annotations version 1.0
* `Dépendance` Suppression de Jieba Analysis version 1.0.3-SNAPSHOT (modified)
* `Dépendance` Suppression de JUnit Jupiter version 5.13.4
* `Dépendance` Suppression de Log4j version 1.2.17
* `Dépendance` Suppression de Android Logging Log4j version 1.0.3
* `Dépendance` Suppression de MLKit Barcode Scanning version 17.3.0
* `Dépendance` Suppression de MLKit Text Recognition Chinese version 16.0.1
* `Dépendance` Suppression de OpenCC version 1.2.2
* `Dépendance` Suppression de Pinyin4j version 2.5.1
* `Dépendance` Suppression de Rapid OCR (bibliothèque locale)
* `Dépendance` Suppression de Retrofit2 Converter Gson version 3.0.0
* `Dépendance` Suppression de Retrofit2 Kotlin Coroutines Adapter version 0.9.2
* `Dépendance` Suppression de Spongy Castle Prov version 1.58.0.0
* `Dépendance` Suppression de Tiny Sign version 0.9

# v6.7.0

###### 2026/03/14

* `Fonctionnalité` Fonction Centre des plugins, prenant en charge l'installation/la desinstallation/la mise a jour des plugins et autres operations (entree: bouton du tiroir d'accueil/onglet d'accueil)
* `Fonctionnalité` Les raccourcis du lanceur dans la page Parametres ajoutent l'option "Plugins", pour acceder a la page Centre des plugins via un raccourci
* `Fonctionnalité` Fonction Historique des versions, prenant en charge l'affichage/la restauration des versions historiques des fichiers modifiables (entree: bouton du tiroir d'accueil/menu du gestionnaire de fichiers/menu de l'editeur de code)
* `Fonctionnalité` Menu "Clavier multifonction" > "Réglages des symboles" dans l'éditeur de code, pour modifier les symboles et les créer/importer/exporter par niveau de configuration
* `Fonctionnalité` Fonction Corbeille, prenant en charge l'affichage/la restauration des fichiers/dossiers supprimes (entree: bouton du tiroir d'accueil)
* `Fonctionnalité` Plugin Paddle OCR (PP-OCRv5), pour la reconnaissance optique de caracteres
* `Fonctionnalité` Module cvt, pour la conversion d'unites de donnees (voir Documentation du projet > [Conversion d'unites](https://supermonster003.github.io/AutoJs6-Documentation/#/cvt))
* `Fonctionnalité` Methode cvt.bytes, pour la conversion d'unites des donnees d'octets (voir Documentation du projet > [Conversion d'unites](https://supermonster003.github.io/AutoJs6-Documentation/#/cvt))
* `Fonctionnalité` Module fmt, pour le formatage des donnees (voir Documentation du projet > [Formatage](https://supermonster003.github.io/AutoJs6-Documentation/#/fmt))
* `Fonctionnalité` Methode fmt.bytes, pour le formatage des donnees d'octets (voir Documentation du projet > [Formatage](https://supermonster003.github.io/AutoJs6-Documentation/#/fmt))
* `Fonctionnalité` Module zip, pour les operations de compression et de decompression de fichiers (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (voir Documentation du projet > [Zip](https://supermonster003.github.io/AutoJs6-Documentation/#/zip))
* `Fonctionnalité` Module mediainfo, pour afficher les informations detaillees des fichiers medias (voir Documentation du projet > [Informations media](https://supermonster003.github.io/AutoJs6-Documentation/#/mediainfo))
* `Fonctionnalité` Methode s13n.bytes, pour la standardisation des donnees d'octets (voir Documentation du projet > [Standardisation](https://supermonster003.github.io/AutoJs6-Documentation/#/s13n))
* `Fonctionnalité` Methode app.isDualInstalled, pour detecter si une application duale est installee (necessite les permissions Shizuku ou Root) _[`issue #450`](https://github.com/SuperMonster003/AutoJs6/issues/450)_
* `Fonctionnalité` Methode device.getSharedDeviceId, pour obtenir un identifiant d'appareil partage unifie entre applications _[`issue #455`](https://github.com/SuperMonster003/AutoJs6/issues/455)_
* `Fonctionnalité` Methode device.setPointerLocation et autres methodes de la serie Toggleable, pour definir ou obtenir l'option systeme de position du pointeur _[`issue #381`](https://github.com/SuperMonster003/AutoJs6/issues/381)_
* `Fonctionnalité` La methode dialogs.build prend en charge les parametres d'option textAllCaps/(positive/negative/neutral)TextAllCaps, pour controler si le texte des boutons est entierement en majuscules
* `Fonctionnalité` Methode images.loadAsync, pour recuperer de maniere asynchrone des ressources d'image reseau _[`issue #327`](https://github.com/SuperMonster003/AutoJs6/issues/327)_
* `Fonctionnalité` Methode ui.getNavigationBarHeight/propriete navigationBarHeight (getter), pour obtenir la hauteur de la barre de navigation _[`issue #456`](https://github.com/SuperMonster003/AutoJs6/issues/456)_
* `Fonctionnalité` Méthodes ui.getVisible(Status/Navigation)BarHeight/propriétés visible(Status/Navigation)BarHeight (getter), pour obtenir la hauteur visible des barres d'état ou de navigation _[`issue #456`](https://github.com/SuperMonster003/AutoJs6/issues/456)_
* `Fonctionnalité` Méthodes http.put/del(ete)/head, pour envoyer différents types de requêtes HTTP
* `Fonctionnalité` Methodes telles que http.getAsync/postAsync/requestAsync, pour envoyer des requetes reseau de maniere asynchrone _[`issue #423`](https://github.com/SuperMonster003/AutoJs6/issues/423)_
* `Fonctionnalité` L'objet body obtenu via les methodes de requete du module http ajoute des methodes telles que stream/saveToFile/close _[`issue #452`](https://github.com/SuperMonster003/AutoJs6/issues/452)_
* `Fonctionnalité` Les methodes de requete du module http prennent en charge des parametres d'option de controle du cache (cacheBody/bodyCacheThresholdBytes)
* `Fonctionnalité` Les methodes de requete du module http prennent en charge des parametres d'option non securises (isInsecure/insecure), pour ignorer les exceptions liees aux certificats _[`issue #417`](https://github.com/SuperMonster003/AutoJs6/issues/417)_
* `Fonctionnalité` Les methodes de requete du module http prennent en charge l'option options.client, pour configurer OkHttpClient.Builder (comme followRedirects, etc.) _[`issue #454`](https://github.com/SuperMonster003/AutoJs6/issues/454)_
* `Fonctionnalité` Propriete auto.state (getter) et propriete shizuku.state (getter), pour obtenir l'etat du service d'accessibilite et du service Shizuku
* `Fonctionnalité` Methode UiObject#isShifted, pour detecter les changements de position des controles _[`issue #469`](https://github.com/SuperMonster003/AutoJs6/issues/469)_
* `Fonctionnalité` Methode UiObject#snapshot, pour capturer l'etat actuel d'un controle _[`issue #469`](https://github.com/SuperMonster003/AutoJs6/issues/469)_
* `Fonctionnalité` Les selecteurs de la serie equivalente (UiSelector#id/text/...) et de la serie contient (UiSelector#xxxContains) prennent en charge les parametres d'expression reguliere
* `Fonctionnalité` Les parametres d'expression reguliere des selecteurs prennent en charge les drapeaux (i, m, s, u)
* `Fonctionnalité` Methodes runtime.(set/is)JavaPrimitiveWrap, pour definir ou obtenir la strategie d'encapsulation des types primitifs Java _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `Fonctionnalité` Méthodes autojs.restart/exit, pour redémarrer ou quitter AutoJs6, avec exécution possible d'un scriptdésigné après redémarrage _[`issue #460`](https://github.com/SuperMonster003/AutoJs6/issues/460)_
* `Fonctionnalité` Methode engines.myEngine().getStartTime(), pour obtenir l'horodatage de demarrage du moteur de script _[`issue #449`](https://github.com/SuperMonster003/AutoJs6/issues/449)_
* `Fonctionnalité` Methode globale crash, pour tester la page de rapport de plantage
* `Fonctionnalité` Methode globale structuredClone, pour effectuer une copie profonde d'objets JavaScript (voir [MDN](https://developer.mozilla.org/zh-CN/docs/Web/API/Window/structuredClone))
* `Fonctionnalité` Les expressions regulieres prennent en charge la syntaxe de lookbehind _[`issue #464`](https://github.com/SuperMonster003/AutoJs6/issues/464)_
* `Fonctionnalité` Le gestionnaire de fichiers ajoute les elements de menu "Deplacer vers" et "Copier vers", avec prise en charge de l'abandon d'operation et de l'affichage de l'etat de progression
* `Fonctionnalité` Le tiroir d'accueil ajoute l'outil "Position du pointeur"
* `Fonctionnalité` Le tiroir d'accueil ajoute l'interrupteur "Acces a tous les fichiers"
* `Fonctionnalité` Option "Afficher des interfaces en arrière-plan" dans le tiroir d'accueil (appareils Xiaomi/Vivo)
* `Fonctionnalité` La page Parametres ajoute l'option "Encapsulation des types primitifs Java" _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `Fonctionnalité` La page Parametres ajoute l'option "Moteur de planification des taches", avec prise en charge de AlarmManager/WorkManager/JobScheduler _[`issue #457`](https://github.com/SuperMonster003/AutoJs6/issues/457)_ _[`issue #434`](https://github.com/SuperMonster003/AutoJs6/issues/434)_ _[`issue #449`](https://github.com/SuperMonster003/AutoJs6/issues/449)_ _[`issue #388`](https://github.com/SuperMonster003/AutoJs6/issues/388)_ _[`issue #378`](https://github.com/SuperMonster003/AutoJs6/issues/378)_ _[`issue #163`](https://github.com/SuperMonster003/AutoJs6/issues/163)_ _[`issue #53`](https://github.com/SuperMonster003/AutoJs6/issues/53)_ _[`issue #21`](https://github.com/SuperMonster003/AutoJs6/issues/21)_
* `Fonctionnalité` La page Parametres ajoute l'option "Icone du lanceur d'application", avec prise en charge des icones adaptatives/icones a fond transparent _[`issue #405`](https://github.com/SuperMonster003/AutoJs6/issues/405)_
* `Fonctionnalité` Option "Stratégie de redémarrage" dans les paramètres, pour choisir si le bouton du tiroir d'accueil utilise le redémarrage rapide
* `Fonctionnalité` La page Parametres ajoute l'option "Delai de demande de permission de capture d'ecran", pour eviter que la fenetre de demande de permission masque l'ecran
* `Fonctionnalité` Les applications empaquetees prennent en charge le demarrage automatique au boot et ajoutent un interrupteur sur la page de configuration
* `Fonctionnalité` Les applications empaquetees prennent en charge les raccourcis d'application (page des journaux/page des parametres)
* `Fonctionnalité` La page de configuration de l'empaquetage ajoute des boutons annuler/retablir/enregistrer
* `Fonctionnalité` Création/modification/suppression/importation/exportation des configurations d'applications empaquetées _[`issue #483`](https://github.com/SuperMonster003/AutoJs6/issues/483)_
* `Fonctionnalité` Outil Scrapers (run-scrapers.mjs), pour actualiser automatiquement les données de construction Gradle ainsi que les données communes et modèles README
* `Fonctionnalité` Outil Gradle Wrapper switcher (gradle-wrapper-switcher), pour changer la version majeure locale de Gradle (comme Gradle 8.x et Gradle 9.x)
* `Correction` Erreur dans la restriction du nombre et des types de parametres de la methode notice _[`issue #462`](https://github.com/SuperMonster003/AutoJs6/issues/462)_
* `Correction` Probleme ou la propriete ui.R (getter) ne pouvait pas etre utilisee correctement
* `Correction` Probleme ou les exceptions generees dans les parametres de callback de la methode ui.post pouvaient echouer silencieusement
* `Correction` Probleme ou des methodes globales telles que isJavaClass/isJavaPackage etaient invalides
* `Correction` Probleme ou le parametre timeout de la methode timers.keepAlive ne fonctionnait pas
* `Correction` Probleme ou les methodes floaty.window/rawWindow ne pouvaient pas accepter de parametres de type chaine _[`issue #467`](https://github.com/SuperMonster003/AutoJs6/issues/467)_
* `Correction` Probleme ou floaty.rawWindow affichait certains controles de maniere anormale a cause du passage d'un contexte incorrect
* `Correction` Probleme ou la methode util.isString etait invalide
* `Correction` Probleme ou util.class[Name]/getClass[Name] pouvait renvoyer des resultats incorrects
* `Correction` Probleme ou util.java.array ne pouvait pas utiliser correctement des parametres de type tels que Boolean
* `Correction` Probleme ou l'objet renvoye par threads.disposable() pouvait etre encapsule de maniere inattendue lors de l'acces aux donnees _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `Correction` Probleme ou, lors de plusieurs appels a la methode console.build, les options de style de la fenetre flottante de journaux n'etaient pas correctement reinitialisees
* `Correction` Probleme ou les options (title/content)BackgroundColor de la methode console.build ecrasaient les options de transparence ou de teinte _[`issue #458`](https://github.com/SuperMonster003/AutoJs6/issues/458)_
* `Correction` En mode serveur, les opérations recréant l'Activity, notamment rotation d'écran et changement de langue, empêchaient la console VSCode d'afficher les journaux _[`issue #385`](https://github.com/SuperMonster003/AutoJs6/issues/385)_
* `Correction` Probleme ou des methodes comme console/toast pouvaient perdre les zeros finaux lors de l'affichage de valeurs Java Double
* `Correction` Probleme ou il etait impossible d'utiliser des methodes comme console/toast pour afficher le type de donnees BigInt
* `Correction` La méthode toast pouvait provoquer une fuite de mémoire en conservant une référence forte à une instance Toast
* `Correction` Probleme ou certains objets globaux pouvaient perdre des proprietes et methodes du prototype JavaScript
* `Correction` Probleme ou l'objet this pouvait pointer incorrectement lors de l'utilisation d'expressions JavaScript comme valeurs d'attributs en syntaxe XML
* `Correction` Probleme ou le parametre d'option linkify de la methode dialogs.build ne fonctionnait pas
* `Correction` Probleme ou la methode dialogs.build pouvait detruire les donnees d'origine du parametre objet
* `Correction` Calcul incorrect de la frequence d'images interne dans la methode setMaxFps du controle canvas
* `Correction` Calcul incorrect de la largeur lors de la concatenation verticale avec la methode images.concat
* `Correction` Probleme ou l'annulation de l'autorisation de la methode images.requestScreenCapture pouvait provoquer un plantage de l'application
* `Correction` Probleme ou les captures obtenues via la methode images.captureScreen pouvaient avoir une orientation incorrecte ou des bordures noires _[`issue #337`](https://github.com/SuperMonster003/AutoJs6/issues/337)_
* `Correction` Probleme ou la valeur 1 etait interpretee par erreur comme un pourcentage lors de l'utilisation de parametres de region dans certaines methodes de images
* `Correction` Probleme ou la fonction du marqueur oneShot echouait lorsqu'une exception survenait dans certaines methodes liees a images _[`issue #372`](https://github.com/SuperMonster003/AutoJs6/issues/372)_
* `Correction` Certaines méthodes images pouvaient provoquer des fuites de mémoire _[`issue #372`](https://github.com/SuperMonster003/AutoJs6/issues/372)_
* `Correction` Probleme ou images.save et la methode ImageWrapper#saveTo ne pouvaient pas ecrire correctement les fichiers lorsque le chemin fourni n'existait pas
* `Correction` Probleme ou la methode ImageWrapper#recycle ne recyclait pas correctement les ressources d'image
* `Correction` Probleme ou certaines methodes surchargees de ocr pouvaient ne pas fonctionner correctement
* `Correction` Probleme ou les resultats obtenus via la methode ocr.detect pouvaient ne pas correspondre a ocr.mode _[`issue #468`](https://github.com/SuperMonster003/AutoJs6/issues/468)_
* `Correction` Impossible d'initialiser correctement ML Kit OCR sur certains appareils (correction expérimentale) _[`issue #8`](https://github.com/SuperMonster003/AutoJs6/issues/8#issuecomment-3117061768)_
* `Correction` Probleme ou les evenements du service d'accessibilite enregistres avec auto.registerEvent pouvaient etre supprimes par erreur par d'autres scripts _[`issue #466`](https://github.com/SuperMonster003/AutoJs6/issues/466)_ _[`issue #343`](https://github.com/SuperMonster003/AutoJs6/issues/343#issuecomment-3263953918)_
* `Correction` Probleme ou la methode UiObject#child pouvait lancer ArrayIndexOutOfBoundsException sur Android 10 _[`issue #416`](https://github.com/SuperMonster003/AutoJs6/issues/416)_
* `Correction` Le contexte Rhino pouvait être incohérent lors des appels aux méthodes des modules intégrés
* `Correction` Probleme ou, apres la creation d'un grand nombre de fenetres flottantes dans un script, des fenetres residuelles pouvaient rester apres la sortie du script
* `Correction` Probleme ou les parametres de configuration de project.json n'etaient pas correctement analyses lors de l'execution d'un projet
* `Correction` Probleme ou le parametre excludedDirs de project.json pouvait provoquer un echec d'analyse du fichier de configuration lors de l'empaquetage d'un projet _[`issue #428`](https://github.com/SuperMonster003/AutoJs6/issues/428)_
* `Correction` Probleme ou les applications empaquetees ne pouvaient pas utiliser correctement les fonctions Paddle OCR et Rapid OCR
* `Correction` Probleme ou la valeur de la cle key dans le fichier de configuration project.json des applications empaquetees pouvait etre modifiee de maniere inattendue
* `Correction` Probleme ou l'icone des cases a cocher pouvait clignoter lors du defilement de la liste "Permissions requises" dans la page de configuration de l'empaquetage
* `Correction` Probleme ou la fonction d'empaquetage pouvait ne pas fonctionner correctement sur Android 7.x
* `Correction` Probleme ou les noms de cles d'origine pouvaient etre modifies lors de l'enregistrement du fichier de configuration d'un projet de script
* `Correction` Probleme ou de grands numeros de version de build ou d'heure de build dans le fichier de configuration d'un projet de script pouvaient provoquer un plantage de l'application
* `Correction` Probleme ou la recuperation ou la reconstruction frequente de ImageReader pouvait provoquer un plantage de l'application a cause de l'absence temporaire d'image disponible dans le tampon
* `Correction` Probleme ou l'observateur d'evenements d'entree InputEventObserver pouvait provoquer un ralentissement notable au demarrage de l'application
* `Correction` Probleme ou le processus de service utilisateur Shizuku ne se terminait pas correctement, provoquant une accumulation de processus _[`issue #474`](https://github.com/SuperMonster003/AutoJs6/issues/474)_
* `Correction` Probleme ou, dans la page Historique des versions, certains systemes affichaient des donnees statistiques incompletes en raison de differences de police
* `Correction` Probleme ou, sur certains appareils, les boutons fonctionnels du gestionnaire de fichiers ne declenchaient pas correctement les evenements de clic (correction tentative) _[`issue #465`](https://github.com/SuperMonster003/AutoJs6/issues/465)_
* `Correction` Probleme ou l'application pouvait planter lors de l'appui sur le bouton retour ou du changement d'onglet apres l'affichage des resultats de recherche du gestionnaire de fichiers
* `Correction` Probleme ou l'interface ne se rafraichissait pas automatiquement apres la suppression de dossiers de projet dans le gestionnaire de fichiers
* `Correction` Probleme ou les lignes vides de l'editeur de code affichaient des caracteres en forme de carre sur certains appareils (correction tentative)
* `Correction` Probleme ou le clavier virtuel pouvait masquer le contenu texte dans l'editeur de code
* `Correction` Probleme ou l'editeur de code autorisait encore la modification du contenu en mode lecture seule
* `Correction` Probleme ou toucher la zone du titre ou certains elements de menu en mode lecture seule provoquait un plantage de l'application dans l'editeur de code
* `Correction` Probleme ou le chargement de gros fichiers dans l'editeur de code pouvait provoquer un plantage de l'application (correction tentative)
* `Correction` Initialisation anormale de l'etat des boutons fonctionnels lorsque l'editeur de code ouvrait automatiquement un nouveau fichier
* `Correction` Probleme ou mettre l'application en arriere-plan pendant l'edition d'un fichier dans l'editeur de code pouvait provoquer un plantage
* `Correction` Probleme ou, sur Android 15+, le bouton fx de l'editeur de code n'affichait pas le panneau rapide des fonctions de module (correction tentative)
* `Correction` Probleme ou ErrorDialogActivity pouvait ne pas demarrer correctement ou disparaitre automatiquement apres un court instant _[`issue #479`](https://github.com/SuperMonster003/AutoJs6/issues/479)_ _[`issue #471`](https://github.com/SuperMonster003/AutoJs6/issues/471)_ _[`issue #414`](https://github.com/SuperMonster003/AutoJs6/issues/414)_ _[`issue #340`](https://github.com/SuperMonster003/AutoJs6/issues/340#issuecomment-2973485826)_
* `Correction` Types de parametres acceptes incorrects dans le constructeur Canvas _[`issue #402`](https://github.com/SuperMonster003/AutoJs6/issues/402)_
* `Correction` Probleme ou la fonction de copie des informations detaillees ne fonctionnait pas dans la page de rapport de plantage
* `Correction` Probleme ou la logique personnalisee du bouton retour cessait de fonctionner sur Android 16+, provoquant un comportement anormal du retour
* `Correction` Probleme ou l'application pouvait planter lorsque les elements de la liste du panneau des taches changeaient frequemment
* `Correction` Probleme ou la couleur du premier plan de la barre de navigation pouvait se comporter anormalement avec le mode nuit lors de l'utilisation de la navigation gestuelle "trois boutons"
* `Correction` Probleme ou la boite de dialogue d'informations de type de fichier APK pouvait ne pas obtenir le nom de l'application ni les informations SDK
* `Correction` Probleme ou, en mode client, une deconnexion suivie d'une reconnexion rapide apres une connexion pouvait provoquer un timeout de handshake et rendre la reconnexion difficile
* `Correction` Probleme ou, en mode client, des operations telles que la rotation de l'ecran ou le changement de langue, recreant l'Activity, faisaient toujours reconstruire la connexion par AutoJs6
* `Correction` Probleme ou, lors de la connexion au plugin VSCode de plusieurs manieres en meme temps, la quantite de journaux affiches pouvait etre multipliee
* `Correction` Probleme ou la generation de code dans la page d'analyse de disposition pouvait echouer avec les controles de collection (correction tentative) _[`issue #328`](https://github.com/SuperMonster003/AutoJs6/issues/328)_
* `Correction` Probleme ou l'interrupteur "Utiliser la touche 'Volume bas' pour controler l'enregistrement" ne fonctionnait pas dans la page Parametres _[`issue #480`](https://github.com/SuperMonster003/AutoJs6/issues/480)_
* `Correction` Probleme ou l'interrupteur "Afficher par-dessus les autres applications" sur les appareils Xiaomi pouvait ouvrir une mauvaise page de parametres
* `Correction` Les coordonnées du code produit par l'enregistrement de scripts pouvaient ne pas correspondre aux pixels réels de l'écran _[`issue #480`](https://github.com/SuperMonster003/AutoJs6/issues/480)_
* `Correction` Probleme ou la premiere action dans les fichiers de code generes par l'enregistrement de scripts (comme toucher ou glisser) etait toujours ignoree
* `Correction` Probleme ou l'execution d'operations sur des fichiers en arriere-plan depuis la boite de dialogue flottante "Executer le script" pouvait provoquer un plantage de l'application
* `Correction` Probleme ou l'etat du bouton flottant pouvait etre reinitialise lors du retour a la page d'accueil apres la fin du cycle de vie de l'Activity d'accueil
* `Correction` Probleme ou, apres l'abandon du telechargement de mise a jour, les paquets reseau continuaient quand meme a etre telecharges en arriere-plan (correction tentative)
* `Correction` Probleme ou la tache Rebuild Project ne pouvait pas se terminer correctement lorsque l'option isCleanup[Paddle/Rapid]Ocr etait activee dans les outils de build
* `Amélioration` Fonctionnalites liees a Paddle OCR (PP-OCRv3) pluginise _[`issue #334`](https://github.com/SuperMonster003/AutoJs6/issues/334)_ _[`issue #331`](https://github.com/SuperMonster003/AutoJs6/issues/331)_ _[`issue #325`](https://github.com/SuperMonster003/AutoJs6/issues/325)_
* `Amélioration` Compatibilite amelioree de la methode runtime.loadJar (by [LYS86](https://github.com/LYS86)) _[`pr #475`](https://github.com/SuperMonster003/AutoJs6/pull/475)_
* `Amélioration` Compatibilite amelioree dans une certaine mesure de la methode ui.getStatusBarHeight/propriete statusBarHeight (getter)
* `Amélioration` Les methodes comme console.log prennent en charge l'affichage d'informations detaillees lors de l'impression d'objets globaux (images, app, ocr, etc.)
* `Amélioration` Les méthodes de console tronquent les données volumineuses selon une limite afin de réduire le temps d'affichage
* `Amélioration` Le compte à rebours initial de la console flottante passe de 6 à 9 secondes
* `Amélioration` Utilisation de files et suppression des verrous dans la console flottante pour améliorer l'efficacité et la fiabilité de ses réglages
* `Amélioration` Les API de couleur du fond de la console flottante (opacité/teinte/couleur de base) suivent mieux les conventions Android _[`issue #458`](https://github.com/SuperMonster003/AutoJs6/issues/458)_
* `Amélioration` La methode dialogs.build prend en charge les parametres d'option natifs de MaterialDialog.Builder
* `Amélioration` La methode dialogs.build prend en charge la correspondance souple de chaines pour les parametres d'option animation/linkify
* `Amélioration` Stabilité et cohérence améliorées des données d'orientation et de dimensions obtenues par device.rotation/orientation/width/height
* `Amélioration` Efficacite d'execution et compatibilite ameliorees des methodes telles que app.launchDual/startDualActivity
* `Amélioration` android.graphics.Paint#setColor prend correctement en charge l'analyse des parametres de couleur tels que ColorInt/ColorHex/ColorName
* `Amélioration` Les messages d'exception des types d'arguments des methodes liees aux modules integres ajoutent des informations de resume de type
* `Amélioration` Les modules intégrés dayjs/cheerio/i18n utilisent un chargement global différé au lieu du mode d'exécution de scripts
* `Amélioration` Optimisation du moment de repli du menu lors du toucher des elements apres le deploiement du bouton flottant dans le gestionnaire de fichiers
* `Amélioration` Le gestionnaire de fichiers/le panneau des taches prennent en charge l'affichage des statistiques du nombre de fichiers/taches
* `Amélioration` Lorsque l'enregistrement echoue dans l'editeur de code, le fichier est automatiquement enregistre en brouillon et prend en charge Enregistrer sous comme nouveau fichier
* `Amélioration` Fluidite amelioree dans une certaine mesure lors du chargement de gros fichiers dans l'editeur de code
* `Amélioration` La fonction "Rechercher/Remplacer" de l'editeur de code prend en charge la persistance d'etat et l'affichage en temps reel du nombre de correspondances
* `Amélioration` Lorsque l'editeur de code invite a enregistrer, il s'assure desormais que l'enregistrement reussit avant de quitter afin de reduire le taux d'echec
* `Amélioration` L'etat du bouton Enregistrer de l'editeur de code correspond mieux a la logique subjective de l'utilisateur
* `Amélioration` L'editeur de code prend en charge l'appui long sur des touches telles que "-", "=", "(", "[", "{", "<"
* `Amélioration` La boite de dialogue du processus d'empaquetage ajoute un bouton "Interrompre"
* `Amélioration` Le mode d'affichage de la boite de dialogue du processus d'empaquetage est ameliore et des statistiques de duree sont ajoutees
* `Amélioration` Lors de l'installation d'applications empaquetees avec une nouvelle configuration, les configurations associees de l'ancienne application seront ecrasees
* `Amélioration` La page de configuration de l'empaquetage coche par defaut les permissions necessaires (WAKE_LOCK/INTERNET/WRITE_EXTERNAL_STORAGE/...) _[`issue #397`](https://github.com/SuperMonster003/AutoJs6/issues/397)_
* `Amélioration` La page de configuration de l'empaquetage prend en charge la lecture et la configuration de davantage d'options (afficher les journaux au lancement/afficher l'ecran de demarrage au lancement/texte du slogan de l'ecran de demarrage/...)
* `Amélioration` La page de parametres des applications empaquetees ajoute un interrupteur de service au premier plan _[`issue #406`](https://github.com/SuperMonster003/AutoJs6/issues/406)_
* `Amélioration` L'enregistrement du fichier de configuration de projet de script ajoute une detection des conflits de noms de cles afin d'eviter toute ambiguite
* `Amélioration` La page de rapport de plantage prend en charge le pincement a deux doigts pour ajuster la taille de police et ajoute des boutons de fonctions courantes
* `Amélioration` Les icones du lanceur d'application prennent en charge les fonctionnalites d'icones adaptatives _[`issue #405`](https://github.com/SuperMonster003/AutoJs6/issues/405)_
* `Amélioration` Lorsque l'analyse des signatures generiques echoue dans le moteur Rhino, un retour aux types de reflection bruts est effectue afin d'ameliorer la disponibilite des methodes reflexives sur les anciennes versions d'Android
* `Amélioration` Les elements de type interrupteur du tiroir d'accueil ajoutent des separateurs, prennent en charge l'appui sur la zone du titre pour afficher une boite de dialogue detaillee et, selon le besoin, un acces rapide aux parametres systeme
* `Amélioration` Au lancement ou au redemarrage de AutoJs6, l'appui sur la zone du titre de "Mode client" dans le tiroir d'accueil permet d'abandonner une tentative de connexion en cours
* `Amélioration` Le mode client prend en charge l'etablissement de connexions via des adresses IPv6 et des noms de domaine
* `Amélioration` Le mode client prend en charge des invites de detection pour les adresses IPv4 a usage special (loopback/broadcast/multicast/reservee/...)
* `Amélioration` Le mode client prend en charge l'affichage et la gestion de l'etat de connexion (corriger l'adresse/interrompre la connexion)
* `Amélioration` Le mode serveur prend en charge l'affichage du nombre de clients connectes
* `Amélioration` La lecture de la permission de notification prend en charge un mecanisme de reconnexion automatique ([requestRebind](https://developer.android.com/reference/android/service/notification/NotificationListenerService#requestRebind(android.content.ComponentName))) afin d'ameliorer la stabilite des fonctions liees a l'ecoute des notifications
* `Amélioration` Le bouton flottant ameliore la securite du lancement d'Activity depuis l'arriere-plan afin d'eviter les plantages de l'application
* `Amélioration` La boite de dialogue "Plus" du bouton flottant utilise un chargement asynchrone des donnees pour un affichage plus fluide
* `Amélioration` La boite de dialogue "Executer le script" du bouton flottant ajoute l'element de menu "Accueil"
* `Amélioration` La boite de dialogue "Executer le script" du bouton flottant prend en charge la minimisation et la restauration d'etat, et fait de son mieux pour maintenir la fenetre residente ou la restaurer automatiquement
* `Amélioration` La permission Shizuku est prise en charge pour l'enregistrement et la lecture de scripts (la fluidite de lecture peut etre quelque peu affectee) _[`issue #320`](https://github.com/SuperMonster003/AutoJs6/issues/320)_
* `Amélioration` La page des parametres de couleur du theme utilise une methode de positionnement rapide pour localiser les couleurs du theme et ameliorer l'efficacite
* `Amélioration` Remplacement du [LocalBroadcastManager](https://developer.android.com/jetpack/androidx/releases/localbroadcastmanager) obsolete par [LiveData](https://developer.android.com/topic/libraries/architecture/livedata) et [SharedFlow](https://developer.android.com/kotlin/flow/stateflow-and-sharedflow)
* `Amélioration` Les scripts de build Gradle ameliorent l'efficacite d'extraction des fichiers au format 7z
* `Amélioration` Les scripts de build Gradle prennent en charge l'obtention de la version detaillee de l'IDE Android Studio (par exemple, "2025.1.4.7")
* `Amélioration` Les scripts de build Gradle prennent en charge la generation automatique des donnees requises par la classe VersionCodesList afin de reduire la latence de demarrage des scripts
* `Amélioration` Utilisation de [Version Catalogs](https://developer.android.com/build/migrate-to-catalogs) pour gerer de maniere centralisee les versions des dependances et plugins Gradle
* `Amélioration` Scripts de build Gradle modularises, avec migration de la logique de build partagee vers build-logic et abstraction sous forme de plugins de convention
* `Amélioration` Utilisation des plugins de convention Gradle pour simplifier la logique de chargement des bibliotheques AAR locales
* `Amélioration` Suppression de l'option Gradle "android.enableJetifier=true" afin de s'adapter a Gradle 9
* `Amélioration` Utilisation de [Toolchain](https://docs.gradle.org/current/userguide/toolchains.html) a la place de sourceCompatibility/targetCompatibility pour reduire les differences d'environnement de build
* `Dépendance` Expandable Layout modularise version 1.6.0
* `Dépendance` Expandable RecyclerView modularise version 3.0.0-RC1
* `Dépendance` Intégration en module de RecyclerView Flexible Divider version 1.4.0
* `Dépendance` Root Shell localise version 1.6
* `Dépendance` Ajout de AndroidX Activity (KTX) version 1.12.2
* `Dépendance` Ajout de AndroidX Core (KTX) version 1.15.0
* `Dépendance` Ajout de AndroidX Work Runtime version 2.11.0
* `Dépendance` Ajout de AndroidX Interpolator version 1.0.0
* `Dépendance` Ajout de Room RxJava2 version 2.8.1
* `Dépendance` Mise a niveau de Android SDK version 35 -> 36
* `Dépendance` Mise a niveau de Gradle 8 version 8.14 -> 8.14.4
* `Dépendance` Mise a niveau de Gradle 9 version 8.14 -> 9.4.0
* `Dépendance` Mise a niveau de Rhino version 1.8.1-SNAPSHOT -> 2.0.0-SNAPSHOT
* `Dépendance` Mise a niveau de Desugar JDK Libs version 2.0.4 -> 2.1.5
* `Dépendance` Mise a niveau de Android Material version 1.12.0 -> 1.13.0
* `Dépendance` Mise a niveau de AndroidX AppCompat version 1.7.0 -> 1.7.1
* `Dépendance` Mise a niveau de AndroidX Room version 2.7.1 -> 2.7.2
* `Dépendance` Mise a niveau de AndroidX WebKit version 1.13.0 -> 1.14.0
* `Dépendance` Mise a niveau de Material Progressbar version 1.4.2 -> 1.6.1
* `Dépendance` Mise à niveau de Apache Commons Lang3 version 3.16.0 -> 3.18.0
* `Dépendance` Mise a niveau de Retrofit2 Retrofit version 2.11.0 -> 2.12.0
* `Dépendance` Mise a niveau de Retrofit2 Converter Gson version 2.11.0 -> 2.12.0
* `Dépendance` Mise a niveau de Retrofit2 RxJava2 version 2.11.0 -> 2.12.0
* `Dépendance` Mise a niveau de Joda Time version 2.12.7 -> 2.14.0
* `Dépendance` Mise a niveau de Gson version 2.11.0 -> 2.13.1
* `Dépendance` Mise a niveau de ARSCLib version 1.3.1 -> 1.3.5
* `Dépendance` Mise a niveau de Jsoup version 1.19.1 -> 1.20.1
* `Dépendance` Mise à niveau de JUnit Jupiter version 5.10.3 -> 5.13.0
* `Dépendance` Mise a niveau de OpenCC version 1.2.0 -> 1.2.2
* `Dépendance` Suppression de Android Support Annotation v7 version 28.0.0
* `Dépendance` Suppression de Android Support AppCompat v7 version 28.0.0
* `Dépendance` Suppression de Android Support RecyclerView v7 version 28.0.0

# v6.6.4

###### 2025/05/31

* `Astuce` Changement d'API : ui.(status/navigation)BarAppearanceLight[By] -> ui.(status/navigation)BarIconLight[By]
* `Fonctionnalité` Méthodes util.dpToPx/spToPx/pxToDp/pxToSp pour la conversion d'unités en pixels
* `Correction` Les sous-titres peuvent s'afficher de manière incomplète lors du passage en mode paysage
* `Correction` Le contenu de certaines pages peut être masqué par la barre de navigation latérale en mode paysage
* `Correction` Zone de coloration de fond de la barre d'état incomplète sur certaines pages sous Android 15 _[`issue #398`](https://github.com/SuperMonster003/AutoJs6/issues/398)_
* `Correction` L'éditeur de code pouvait écrire des fichiers avec un encodage peu fiable, entraînant des erreurs de décodage (tentative de correction)
* `Amélioration` Meilleure adaptation de la disposition de la page À propos de l'application et du développeur, et suppression de catégories de disposition inutiles
* `Amélioration` Instructions pour localiser les pages de paramètres dans la section de compilation du README.md _[`issue #404`](https://github.com/SuperMonster003/AutoJs6/issues/404)_
* `Dépendance` Ajout de AndroidX ConstraintLayout version 2.2.1

# v6.6.3

###### 2025/05/27

* `Fonctionnalité` Historique des versions, pour consulter les changements et statistiques en plusieurs langues
* `Fonctionnalité` Méthode timers.keepAlive (désormais globale) pour maintenir le script actif
* `Fonctionnalité` Méthodes d'écoute d'événements telles que engines.on('start/stop/error', callback) pour les événements globaux du moteur
* `Fonctionnalité` Méthode images.detectMultiColors pour la vérification de couleurs multipoints _[`issue #374`](https://github.com/SuperMonster003/AutoJs6/issues/374)_
* `Fonctionnalité` Méthodes images.matchFeatures/detectAndComputeFeatures : recherche d'image en pleine résolution (Réf. [Auto.js Pro](https://g.pro.autojs.org/)) _[`issue #366`](https://github.com/SuperMonster003/AutoJs6/issues/366)_
* `Fonctionnalité` Méthode images.compressToBytes pour compresser une image et générer un tableau d'octets
* `Fonctionnalité` Méthode images.downsample, pour sous-échantillonner une image et renvoyer un nouvel objet ImageWrapper
* `Fonctionnalité` Méthode ui.keepScreenOn pour garder l'écran allumé lorsque la page UI a le focus
* `Fonctionnalité` Propriété ui.root (getter) pour obtenir le nœud "conteneur racine du contenu de fenêtre" du layout UI
* `Fonctionnalité` Les éléments webview acceptent des interfaces Web basées sur JsBridge (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (voir Exemples de code > Dispositions > HTML interactif/Vue2 + Vant (SFC)) _[`issue #281`](https://github.com/SuperMonster003/AutoJs6/issues/281)_
* `Fonctionnalité` L'inspecteur de layout permet de masquer des contrôles (par [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #371`](https://github.com/SuperMonster003/AutoJs6/pull/371)_ _[`issue #355`](https://github.com/SuperMonster003/AutoJs6/issues/355)_
* `Correction` Le contenu de la documentation en ligne dans l'onglet Docs et l'activité Docs pouvait être recouvert par la barre de navigation système
* `Correction` Sur certaines pages, cliquer sur les boutons de la Toolbar pouvait déclencher par erreur l'événement de clic sur le titre
* `Correction` Sur certains appareils, les lignes vides de l'editeur de code affichaient des caracteres en forme de carre; correction tentative
* `Correction` La boîte de dialogue du sélecteur de couleurs dans les paramètres de couleur du thème pouvait se superposer indéfiniment
* `Correction` La couleur d'arrière-plan de la barre d'état sur certaines pages Android 15 ne suivait pas dynamiquement la couleur du thème
* `Correction` La touche volume + ne stoppait pas tous les scripts lorsque le service d'accessibilité était désactivé
* `Correction` Chevauchement du clavier IME lors de l'édition d'un contenu de diffusion personnalisé dans la page des tâches planifiées
* `Correction` Les contrôles dans les éléments webview ne pouvaient pas activer correctement le clavier virtuel
* `Correction` La boîte de dialogue d'information APK pouvait ne pas récupérer le nom de l'application ni les informations SDK
* `Correction` Le code d'exemple du gestionnaire de fichiers pouvait ne pas charger automatiquement le contenu des sous-dossiers à l'entrée d'un répertoire de projet
* `Correction` Le contenu supérieur du mode UI sous Android 15 était recouvert par la barre d'état
* `Correction` Le module dialogs ne pouvait pas utiliser la propriété customView _[`issue #364`](https://github.com/SuperMonster003/AutoJs6/issues/364)_
* `Correction` Le paramètre d'expression de dialogs.input pouvait ne pas retourner le résultat d'exécution
* `Correction` L'utilisation de JavaAdapter provoquait un débordement de pile ClassLoader _[`issue #376`](https://github.com/SuperMonster003/AutoJs6/issues/376)_
* `Correction` console.setContentTextColor entraînait la perte de la couleur de texte par défaut _[`issue #346`](https://github.com/SuperMonster003/AutoJs6/issues/346)_
* `Correction` console.setContentBackgroundColor n'acceptait pas les noms de couleur _[`issue #384`](https://github.com/SuperMonster003/AutoJs6/issues/384)_
* `Correction` images.compress ajuste désormais la qualité d'encodage au lieu de réduire les pixels
* `Correction` La méthode images.resize ne fonctionnait pas correctement
* `Correction` engines.all pouvait déclencher ConcurrentModificationException _[`issue #394`](https://github.com/SuperMonster003/AutoJs6/issues/394)_
* `Correction` Formats de date incorrects dans certaines langues du README.md
* `Correction` La compilation Gradle pouvait échouer à cause d'une longueur invalide d'archive de bibliothèque _[`issue #389`](https://github.com/SuperMonster003/AutoJs6/issues/389)_
* `Amélioration` Ajout de séparateurs dégradés dans le menu de l'inspecteur de layout pour regrouper les fonctions
* `Amélioration` project.json prend désormais en charge l'option permissions pour les projets de script (par [wirsnow](https://github.com/wirsnow)) _[`pr #391`](https://github.com/SuperMonster003/AutoJs6/pull/391)_ _[`issue #362`](https://github.com/SuperMonster003/AutoJs6/issues/362)_
* `Amélioration` Lors de l'empaquetage d'un fichier unique, les permissions déclarées par l'application installée sont lues et cochées automatiquement _[`issue #362`](https://github.com/SuperMonster003/AutoJs6/issues/362)_
* `Amélioration` Portée d'adaptation de la couleur de thème élargie et prise en charge de plus de types de widgets
* `Amélioration` Largeur du tiroir d'accueil adaptée aux écrans paysage ou ultra-larges
* `Amélioration` Ajout de layouts horizontaux et petit écran pour les pages À propos de l'application et Développeur
* `Amélioration` Les boîtes de dialogue de la page Paramètres proposent l'option "Utiliser la valeur par défaut"
* `Amélioration` Le bouton flottant du gestionnaire de fichiers se masque automatiquement lorsqu'on touche en dehors
* `Amélioration` Le chargement asynchrone améliore la fluidité de défilement du gestionnaire de fichiers
* `Amélioration` Le formateur de code prend désormais en charge les opérateurs `??`, `?.`, `??=`
* `Amélioration` L'éditeur de code permet la lecture et l'écriture de fichiers en GB18030, UTF-16 (LE/BE), Shift_JIS et autres encodages
* `Amélioration` L'éditeur de code prend en charge l'affichage des informations détaillées du fichier (chemin/encodage/retour à la ligne/nombre total d'octets et de caractères, etc.) _[`issue #395`](https://github.com/SuperMonster003/AutoJs6/issues/395)_
* `Amélioration` Ajout de messages d'erreur pour les actions d'intent (éditer / voir / installer / envoyer / lire, etc.)
* `Amélioration` L'attribut url de webview prend en charge les chemins relatifs
* `Amélioration` Le paramètre path de ImageWrapper#saveTo prend en charge les chemins relatifs
* `Amélioration` images.save permet la compression de fichiers PNG lors de l'utilisation du paramètre quality _[`issue #367`](https://github.com/SuperMonster003/AutoJs6/issues/367)_
* `Amélioration` Possibilité de vider les enregistrements de mises à jour ignorées et les adresses de connexion en mode client
* `Amélioration` Les informations de mise à jour de version sont affichées dans la langue de l'interface
* `Amélioration` Contenu et format des messages d'exception de script améliorés dans la console
* `Amélioration` Le code d'exemple permet de réinitialiser un dossier à son contenu initial
* `Amélioration` Efficacité accrue lors de la vérification des informations de signature APK
* `Amélioration` Optimisation de l'efficacité d'affichage et de présentation des informations pour les fichiers APK/médias
* `Amélioration` Le script de build Gradle améliore sa capacité d'adaptation aux nouvelles versions _[`discussion #369`](https://github.com/SuperMonster003/AutoJs6/discussions/369)_
* `Dépendance` Inclus Material Dialogs version 0.9.6.0 (modularise)
* `Dépendance` Inclus Material Date Time Picker version 4.2.3 (modularise)
* `Dépendance` Inclus libimagequant version 2.17.0 (localisé)
* `Dépendance` Inclus libpng version 1.6.49 (localisé)
* `Dépendance` Ajouté ICU4J version 77.1
* `Dépendance` Ajouté Jsoup version 1.19.1
* `Dépendance` Ajouté Material Progressbar version 1.4.2
* `Dépendance` Ajouté Flexmark Java HTML to Markdown version 0.64.8
* `Dépendance` Mise à jour Gradle 8.14-rc-1 -> 8.14
* `Dépendance` Mise à jour AndroidX Room 2.7.0 -> 2.7.1

# v6.6.2

###### 2025/04/16

* `Fonctionnalité` Méthodes ui.statusBarAppearanceLight/statusBarAppearanceLightBy/navigationBarColor et similaires, pour définir le style des barres d'état et de navigation
* `Fonctionnalité` Attribut ui.statusBarHeight (getter) servant à obtenir la hauteur de la barre d'état _[`issue #357`](https://github.com/SuperMonster003/AutoJs6/issues/357)_
* `Fonctionnalité` Méthode images.flip pour retourner une image _[`issue #349`](https://github.com/SuperMonster003/AutoJs6/issues/349)_
* `Fonctionnalité` Ajout de l'option "extension de fichier" dans la page des paramètres
* `Fonctionnalité` Groupes, localisation, recherche, historique et palette enrichie dans la page des couleurs du thème
* `Correction` Problème où la couleur de fond de la barre d'état sur Android 15 ne correspond pas à celle du thème
* `Correction` Problème où la méthode plugins.load ne charge pas correctement les plugins _[`issue #290`](https://github.com/SuperMonster003/AutoJs6/issues/290)_
* `Correction` Problème où la bibliothèque dx ne fonctionne pas correctement sur Android 7.x _[`issue #293`](https://github.com/SuperMonster003/AutoJs6/issues/293)_
* `Correction` Problème où ScriptRuntime peut présenter un état de synchronisation anormal lors de l'utilisation de require pour importer des modules intégrés (solution provisoire) _[`issue #298`](https://github.com/SuperMonster003/AutoJs6/issues/298)_
* `Correction` Problème où le module notice ne dispose pas des méthodes d'extension telles que getBuilder _[`issue #301`](https://github.com/SuperMonster003/AutoJs6/issues/301)_
* `Correction` Problème où les méthodes shizuku/shell n'acceptent pas les paramètres de type chaîne _[`issue #310`](https://github.com/SuperMonster003/AutoJs6/issues/310)_
* `Correction` Problème où la méthode colors.pixel n'accepte pas les paramètres d'images à canal unique _[`issue #350`](https://github.com/SuperMonster003/AutoJs6/issues/350)_
* `Correction` Problème où les méthodes engines.execScript/execScriptFile utilisent un répertoire de travail par défaut incorrect lors de l'exécution des scripts _[`issue #358`](https://github.com/SuperMonster003/AutoJs6/issues/358)_ _[`issue #340`](https://github.com/SuperMonster003/AutoJs6/issues/340)_ _[`issue #339`](https://github.com/SuperMonster003/AutoJs6/issues/339)_
* `Correction` Problème où floaty.window/floaty.rawWindow ne peut pas être exécuté dans un thread secondaire
* `Correction` floaty.getClip pouvait échouer à obtenir le contenu du presse-papiers _[`issue #341`](https://github.com/SuperMonster003/AutoJs6/issues/341)_
* `Correction` Problème où ui.inflate renvoie un résultat auquel il manque les méthodes de prototype telles que attr, on et click
* `Correction` Problème où le contexte de portée n'est pas correctement lié lors de l'utilisation de la syntaxe XML pour utiliser une expression JavaScript comme valeur d'attribut _[`issue #319`](https://github.com/SuperMonster003/AutoJs6/issues/319)_
* `Correction` Les exceptions de certains appels de méthode ne pouvaient pas être interceptées par un bloc try/catch _[`issue #345`](https://github.com/SuperMonster003/AutoJs6/issues/345)_
* `Correction` Problème où la génération de code dans la page d'analyse de la mise en page peut provoquer un crash de l'application _[`issue #288`](https://github.com/SuperMonster003/AutoJs6/issues/288)_
* `Correction` Problème où les applications packagées ne peuvent pas utiliser correctement le module shizuku _[`issue #227`](https://github.com/SuperMonster003/AutoJs6/issues/227)_ _[`issue #231`](https://github.com/SuperMonster003/AutoJs6/issues/231)_ _[`issue #284`](https://github.com/SuperMonster003/AutoJs6/issues/284)_ _[`issue #287`](https://github.com/SuperMonster003/AutoJs6/issues/287)_ _[`issue #304`](https://github.com/SuperMonster003/AutoJs6/issues/304)_
* `Correction` Problème dans l'éditeur de code où le passage à la fin d'une ligne peut positionner le curseur au début de la ligne suivante
* `Correction` Problème où des clics rapides consécutifs sur des éléments de type dialogue dans la page des paramètres peuvent provoquer un crash de l'application
* `Amélioration` Optimisation de la taille du fichier APK pour le modèle d'application packagée
* `Amélioration` L'application (et les applications packagées) prend désormais en charge davantage de permissions _[`issue #338`](https://github.com/SuperMonster003/AutoJs6/issues/338)_
* `Amélioration` La page de configuration de packaging prend maintenant en charge les options de bibliothèque Pinyin
* `Amélioration` Optimisation du fond de la barre d'état et de la couleur du texte dans la page principale des applications packagées
* `Amélioration` Ajout d'interrupteurs pour les permissions spéciales (accès à tous les fichiers et envoi de notifications) dans la page des paramètres des applications packagées _[`issue #354`](https://github.com/SuperMonster003/AutoJs6/issues/354)_
* `Amélioration` Les textes et icônes des contrôles s'ajustent automatiquement selon la luminosité du thème
* `Amélioration` Amélioration de l'expérience visuelle lorsque le contraste entre la couleur du contrôle et le fond est faible
* `Amélioration` Amélioration de la compatibilité du contrôle d'entrée HEX dans la palette de couleurs lors du collage de valeurs depuis le presse-papiers
* `Amélioration` La barre de navigation de l'application est désormais configurée pour être transparente ou semi-transparente afin d'améliorer l'expérience visuelle
* `Amélioration` Le mode UI par défaut de la barre d'état et de la barre de navigation est défini sur la couleur `md_grey_50` en mode clair
* `Amélioration` L'interrupteur du service d'accessibilité dans le tiroir de la page d'accueil se synchronise désormais avec le code du script
* `Amélioration` La page de documentation de l'accueil prend désormais en charge des boutons de recherche bidirectionnels
* `Amélioration` L'onglet "Fichiers" de la page d'accueil permet de changer la visibilité du bouton flottant par un appui long
* `Amélioration` Le titre de l'éditeur de code supporte désormais l'ajustement automatique de la taille de la police
* `Amélioration` La visibilité du bouton flottant dans la page des journaux est liée aux actions de défilement de la liste
* `Amélioration` Le fichier de configuration project.json du projet de script prend désormais en charge davantage d'options de packaging _[`issue #305`](https://github.com/SuperMonster003/AutoJs6/issues/305)_ _[`issue #306`](https://github.com/SuperMonster003/AutoJs6/issues/306)_
* `Amélioration` Le fichier project.json prend désormais en charge une correspondance plus souple des noms d'option ainsi qu'une compatibilité avec les alias
* `Amélioration` La boîte de dialogue d'information sur le type de fichier APK inclut désormais la taille du fichier et des informations sur le schéma de signature
* `Amélioration` La boîte de dialogue d'information sur le type de fichier APK prend désormais en charge des écouteurs de clic pour copier le texte et accéder aux détails de l'application
* `Amélioration` Tentative de restauration des packages préfixés par com.stardust afin d'améliorer la compatibilité du code _[`issue #290`](https://github.com/SuperMonster003/AutoJs6/issues/290)_
* `Amélioration` Les méthodes floaty.window/floaty.rawWindow supportent désormais l'exécution sur le thread principal ainsi que sur des threads secondaires
* `Amélioration` La méthode globale getClip utilise désormais floaty.getClip au besoin pour améliorer la compatibilité
* `Amélioration` Amélioration de la compatibilité de files.path et des méthodes associées lorsqu'une valeur nulle est fournie pour le chemin
* `Amélioration` Synchronisation avec la dernière version officielle du moteur Rhino et adaptations nécessaires du code
* `Amélioration` Amélioration du README.md pour mieux documenter la construction et l'exécution du projet _[`issue #344`](https://github.com/SuperMonster003/AutoJs6/issues/344)_
* `Dépendance` Ajout d'Eclipse Paho Client Mqtt V3 version 1.1.0 _[`issue #330`](https://github.com/SuperMonster003/AutoJs6/issues/330)_
* `Dépendance` Mise à jour de la version de Android SDK de 34 à 35
* `Dépendance` Mise à jour de Gradle de 8.12 à 8.14-rc-1
* `Dépendance` Mise à jour de Rhino de 1.8.0-SNAPSHOT à 1.8.1-SNAPSHOT
* `Dépendance` Mise à niveau de AndroidX RecyclerView version 1.3.2 -> 1.4.0
* `Dépendance` Mise à jour d'AndroidX Room de 2.6.1 à 2.7.0
* `Dépendance` Mise à jour d'AndroidX WebKit de 1.12.1 à 1.13.0
* `Dépendance` Mise à jour de Pinyin4j de 2.5.0 à 2.5.1

# v6.6.1

###### 2025/01/01

* `Fonctionnalité` Module Pinyin pour la conversion du pinyin chinois (Consultez la documentation du projet > [Pinyin chinois](https://supermonster003.github.io/AutoJs6-Documentation/#/pinyin))
* `Fonctionnalité` Module Pinyin4j pour la conversion du pinyin chinois (Consultez la documentation du projet > [Pinyin chinois](https://supermonster003.github.io/AutoJs6-Documentation/#/pinyin4j))
* `Fonctionnalité` Méthodes UiObject#isSimilar et UiObjectCollection#isSimilar, pour déterminer la similarité de composants ou collections
* `Fonctionnalité` Méthode globale currentComponent, pour obtenir le nom du composant actuellement actif
* `Correction` Problème empêchant la compilation correcte du projet dans certains environnements suite à un retour à une ancienne version
* `Correction` Exception "valeur non primitive" pouvant survenir lors de l'appel à des méthodes inexistantes
* `Correction` Problème empêchant l'ajout correct de raccourcis de script sur certains appareils (correction provisoire) _[`issue #221`](https://github.com/SuperMonster003/AutoJs6/issues/221)_
* `Correction` Erreur de restriction de type de paramètre dans les méthodes automator.click/longClick _[`issue #275`](https://github.com/SuperMonster003/AutoJs6/issues/275)_
* `Correction` Problème avec les sélecteurs ne prenant pas en charge les paramètres de type ConsString _[`issue #277`](https://github.com/SuperMonster003/AutoJs6/issues/277)_
* `Correction` Problème d'absence des méthodes et propriétés propres aux instances UiObjectCollection
* `Amélioration` La page de configuration de packaging prend maintenant en charge la configuration de signature, la gestion du keystore et les parametres d'autorisation (by [luckyloogn](https://github.com/luckyloogn)) _[`pr #286`](https://github.com/SuperMonster003/AutoJs6/pull/286)_
* `Amélioration` Convertir automatiquement le chinois simplifié en pinyin (y compris les caractères à tons multiples) pour les suffixes de noms de paquet générés lors de l'empaquetage de fichiers uniques
* `Amélioration` Amélioration de la précision de la reconnaissance du nom du package actuel et de l'activité en cours de la fenêtre flottante (Priorité : Shizuku > Root > A11Y)
* `Amélioration` Amélioration de la précision de la reconnaissance de currentPackage et currentActivity (Priorité : Shizuku > Root > A11Y)
* `Amélioration` Rétablissement de la sélection du texte d'une entrée de journal par double appui ou appui long _[`issue #280`](https://github.com/SuperMonster003/AutoJs6/issues/280)_
* `Amélioration` Récupérer autant d'informations critiques que possible pour les projets de script en cas de corruption du fichier project.json
* `Amélioration` Soutien des arguments négatifs dans les méthodes UiSelector#findOnce et UiSelector#find
* `Amélioration` Prise en charge des formes abrégées supplémentaires pour les préfixes de noms de paquet dans les sélecteurs liés aux éléments de l'interface utilisateur et aux className (par exemple RecyclerView, Snackbar, etc.)
* `Amélioration` Amélioration de l'adaptabilité des méthodes app.startActivity/startDualActivity
* `Amélioration` Synchroniser le code en amont le plus récent du moteur Rhino et l'adapter au projet existant
* `Dépendance` Ajout de Pinyin4j version 2.5.0
* `Dépendance` Ajout de Jieba Analysis version 1.0.3-SNAPSHOT (modifiée)
* `Dépendance` Mise à niveau de la version de Gradle de 8.11.1 à 8.12

# v6.6.0

###### 2024/12/02 - Réécriture du module intégré, mise à jour avec prudence

* `Astuce` Les modules intégrés sont réécrits en Kotlin pour améliorer l'efficacité d'exécution des scripts, mais des améliorations itératives sont nécessaires
* `Astuce` Le fichier init.js intégré est vide par défaut, permettant aux développeurs d'étendre les modules intégrés ou de monter des modules externes.
* `Fonctionnalité` Modules axios/cheerio, pour les requêtes réseau et l'analyse HTML (Ref to [AutoX](https://github.com/kkevsekk1/AutoX))
* `Fonctionnalité` Module sqlite, pour les opérations de base de données SQLite (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (voir Documentation du projet > [SQLite](https://supermonster003.github.io/AutoJs6-Documentation/#/sqlite))
* `Fonctionnalité` Module MIME pour le traitement et l'analyse des chaînes de type MIME (Voir la documentation du projet > [MIME](https://supermonster003.github.io/AutoJs6-Documentation/#/mime))
* `Fonctionnalité` Module nanoid, pour générer des identifiants textuels (Ref to [ai/nanoid](https://github.com/ai/nanoid))
* `Fonctionnalité` Module Sysprops pour obtenir des données de configuration de l'environnement d'exécution (Voir la documentation du projet > [Propriétés système](https://supermonster003.github.io/AutoJs6-Documentation/#/sysprops))
* `Fonctionnalité` Le module OCR prend en charge le moteur [Rapid OCR](https://github.com/RapidAI/RapidOCR)
* `Fonctionnalité` L'analyse de la mise en page prend en charge le changement de fenêtre (Réf. à [Auto.js Pro](https://g.pro.autojs.org/))
* `Fonctionnalité` Méthode auto.clearCache, pour vider le cache des composants (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Fonctionnalité` Méthode threads.pool, pour créer et utiliser des pools de fils d'exécution (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Fonctionnalité` La méthode images.matchTemplate accepte l'option useTransparentMask, pour la recherche d'images avec transparence (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Fonctionnalité` Méthode images.requestScreenCaptureAsync, pour demander l'autorisation de capture d'écran de façon asynchrone en mode UI (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Fonctionnalité` La méthode images.requestScreenCapture accepte l'option isAsync, pour obtenir des captures d'écran de façon asynchrone (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Fonctionnalité` Méthodes d'écoute telles que images.on('screen_capture', callback), pour surveiller la disponibilité des captures d'écran (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Fonctionnalité` Méthode images.stopScreenCapture, pour libérer explicitement les ressources associées à la demande de capture (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Fonctionnalité` Les méthodes images.psnr/mse/ssim/mssim/hist/ncc et images.getSimilarity pour obtenir des mesures de similarité d'image
* `Fonctionnalité` La méthode images.isGrayscale pour déterminer si une image est en niveaux de gris
* `Fonctionnalité` Méthode images.invert, pour inverser les couleurs d'une image
* `Fonctionnalité` Les méthodes s13n.point/time pour normaliser les objets de point et de durée (Voir la documentation du projet > [Normalisation](https://supermonster003.github.io/AutoJs6-Documentation/#/s13n))
* `Fonctionnalité` Méthodes du module console relatives à gravity (positionnement), touchThrough (passage des appuis), backgroundTint (teinte du fond) et autres réglages (voir Documentation du projet > [Console](https://supermonster003.github.io/AutoJs6-Documentation/#/console))
* `Fonctionnalité` Méthodes Mathx.randomInt/randomFloat, pour obtenir des entiers ou nombres flottants aléatoires dans une plage donnée
* `Fonctionnalité` Les méthodes app.launchDual/startDualActivity pour gérer le lancement double d'applications (Nécessite des autorisations Shizuku ou Root) (Expérimental)
* `Fonctionnalité` La méthode app.kill pour arrêter de force une application (Nécessite des autorisations Shizuku ou Root)
* `Fonctionnalité` Méthode floaty.getClip, pour obtenir le presse-papiers en donnant le focus à une fenêtre flottante
* `Correction` Fuite de mémoire dans le View Binding des sous-classes de Fragment (par exemple, [DrawerFragment](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/ui/main/drawer/DrawerFragment.kt#L369) / [ExplorerFragment](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/ui/main/scripts/ExplorerFragment.kt#L48))
* `Correction` Fuite de mémoire d'instance dans des classes telles que [ScreenCapture](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/core/image/capture/ScreenCapturer.java#L70) / [ThemeColorPreference](https://github.com/SuperMonster003/AutoJs6/blob/10960ddbee71f75ef80907ad5b6ab42f3e1bf31e/app/src/main/java/org/autojs/autojs/ui/settings/ThemeColorPreference.kt#L21)
* `Correction` Problème causant le crash de l'application lors de la demande de permissions de capture d'écran sur Android 14 (par [chenguangming](https://github.com/chenguangming)) _[`pr #242`](https://github.com/SuperMonster003/AutoJs6/pull/242)_
* `Correction` Problème causant le crash de l'application lors du démarrage du service en premier plan sur Android 14
* `Correction` Problème avec le bouton d'exécution dans l'éditeur de code qui ne s'allume pas correctement sur Android 14
* `Correction` Exception 'FAILED ASSERTION' dans la fonction de débogage de l'éditeur de code
* `Correction` Problème d'impossibilité de déboguer à nouveau correctement après la fermeture de l'éditeur pendant le processus de débogage de l'éditeur de code
* `Correction` Problème de saut potentiel de caractères de fin lors du saut à la fin de la ligne dans l'éditeur de code
* `Correction` L'application peut ne pas fonctionner correctement après l'empaquetage en raison de fichiers de bibliothèque nécessaires manquants _[`issue #202`](https://github.com/SuperMonster003/AutoJs6/issues/202)_ _[`issue #223`](https://github.com/SuperMonster003/AutoJs6/issues/223)_ _[`pr #264`](https://github.com/SuperMonster003/AutoJs6/pull/264)_
* `Correction` Problème avec l'application empaquetée ne pouvant pas utiliser correctement le module opencc
* `Correction` Crash de l'application lors de l'édition du projet en raison de ressources d'icône spécifiées manquantes _[`issue #203`](https://github.com/SuperMonster003/AutoJs6/issues/203)_
* `Correction` Incapacité à utiliser correctement les paramètres pour obtenir les ressources de capture d'écran de l'orientation spécifiée lorsqu'on demande des permissions de capture d'écran
* `Correction` Problème avec certains appareils incapables d'ajouter correctement des raccourcis de script (Correction d'essai) _[`issue #221`](https://github.com/SuperMonster003/AutoJs6/issues/221)_
* `Correction` Problème de retard cumulatif de l'envoi de requêtes avec des méthodes liées à l'envoi de requêtes dans le module http _[`issue #192`](https://github.com/SuperMonster003/AutoJs6/issues/192)_
* `Correction` Le service Shizuku peut ne pas fonctionner correctement avant qu'AutoJs6 n'entre dans la page principale de l'activité (Correction d'essai) _[`issue #255`](https://github.com/SuperMonster003/AutoJs6/issues/255)_
* `Correction` La méthode random(min, max) peut avoir des résultats hors limites
* `Correction` Problème où le paramètre de type de résultat des méthodes pickup ne peut pas passer correctement des tableaux vides
* `Correction` Problème de rectangle de contrôle obtenu par UiObject#bounds() pouvant être modifié par inadvertance, brisant son immutabilité
* `Correction` Le démarrage automatique du service d'accessibilité peut rencontrer des problèmes de service anormaux (Correction d'essai)
* `Correction` Problème avec les éléments texte/bouton/entrée où le texte contenant des guillemets doubles de largeur réduite ne peut pas être analysé correctement
* `Correction` Problème avec les éléments text/textswitcher où la fonctionnalité de l'attribut autoLink échoue
* `Correction` Problème avec différents scripts partageant par erreur le même objet ScriptRuntime
* `Correction` Les variables globales HEIGHT et WIDTH avaient perdu leurs accesseurs dynamiques getter
* `Correction` Problème avec un temps de démarrage potentiellement élevé causé par le chargement de RootShell au démarrage du script
* `Correction` Le réglage de la couleur de fond de la console flottante supprimait ses coins arrondis
* `Correction` Un clignotement pouvait survenir à l'ouverture de la page des journaux depuis l'activité principale
* `Correction` Problème de déclenchement du changement de ViewPager lors du glissement du contrôle WebView à gauche ou à droite sur la page de document de la page d'accueil
* `Correction` Problème avec le gestionnaire de fichiers incapable de reconnaître les extensions de fichier contenant des lettres majuscules
* `Correction` Le gestionnaire de fichiers peut ne pas reconnaître automatiquement le projet lors de la première entrée dans le répertoire du projet
* `Correction` Problème avec la page du gestionnaire de fichiers incapable de se rafraîchir automatiquement après la suppression du dossier
* `Correction` Problème avec le tri des fichiers et des dossiers dans le gestionnaire de fichiers où les noms de lettre initiale ASCII sont mis en arrière
* `Amélioration` Amelioration de l'experience des indications au toucher pour le controle "ABI indisponible" dans la page de configuration de packaging
* `Amélioration` Lors de l'empaquetage d'un fichier unique, remplissage automatique d'un nom de package normalisé approprié et indication du filtrage des caractères invalides
* `Amélioration` Le paquet de fichier unique prend en charge la configuration automatique de l'icône et l'incrémentation automatique du numéro et du nom de version basé sur l'application du même nom de paquet installée
* `Amélioration` Le fichier de configuration du paquet prend en charge l'option abis/libs pour spécifier la bibliothèque et l'architecture ABI incluses par défaut
* `Amélioration` Prend en charge les indications de messages pertinents lorsque les options abis/libs du fichier de configuration du paquet sont invalides ou non disponibles
* `Amélioration` Prend en charge l'utilisation de Shizuku pour contrôler l'interrupteur d'affichage 'Localisation du pointeur'
* `Amélioration` Prend en charge l'utilisation de Shizuku pour contrôler les interrupteurs de permission 'Médias de projection' et 'Modifier les paramètres sécurisés'
* `Amélioration` automator.gestureAsync/gesturesAsync prend en charge les paramètres de fonction de rappel
* `Amélioration` Le module tasks utilise une méthode synchrone pour les opérations de base de données afin d'éviter les incohérences potentielles d'accès aux données
* `Amélioration` Le mode d'exécution de scripts prend en charge les paramètres de mode de séparation par symbole pipeline (par exemple, en commençant par `"ui|auto";`)
* `Amélioration` Le mode d'exécution de scripts prend en charge les guillemets simples et guillemets inversés et permet d'omettre les points-virgules (par exemple, en commençant par `'ui';` ou `'ui'`)
* `Amélioration` Le mode d'exécution de scripts prend en charge l'importation rapide des modules d'extension intégrés tels que axios, cheerio, et dayjs (par exemple, en commençant par `"axios";`)
* `Amélioration` Le mode d'exécution de scripts prend en charge les paramètres de mode x ou jsox pour activer rapidement les modules d'extension d'objets intégrés JavaScript (par exemple, en commençant par `"x";`)
* `Amélioration` Les propriétés src et path de l'élément img acceptent des chemins locaux relatifs (comme `<img src="a.png" />`)
* `Amélioration` L'éditeur de code prend en charge la détermination intelligente de l'emplacement d'insertion lors de l'importation de classes Java et de noms de paquets
* `Amélioration` Le module images prend en charge l'utilisation des chemins directement comme paramètres d'image
* `Amélioration` importPackage prend en charge les paramètres de chaîne
* `Amélioration` Reconnaissance intelligente des adresses IP importées du presse-papiers en mode client et conversion intelligente de la touche espace
* `Amélioration` Le gestionnaire de fichiers prend en charge la sélection de préfixes par défaut lors de la création de nouveaux fichiers et génère automatiquement un suffixe numérique approprié
* `Amélioration` Le gestionnaire de fichiers informe spécifiquement sur le message d'exception lors de l'exécution du projet _[`issue #268`](https://github.com/SuperMonster003/AutoJs6/issues/268)_
* `Amélioration` Le gestionnaire de fichiers prend en charge plus de types et affiche les symboles d'icône correspondants (prend en charge plus de 800 types de fichiers)
* `Amélioration` Les types de fichiers éditables (jpg/doc/pdf/...) dans le gestionnaire de fichiers ont ajouté des boutons d'édition
* `Amélioration` Les fichiers APK dans le gestionnaire de fichiers prennent en charge la visualisation des informations de base, des informations du manifest et de la liste des permissions
* `Amélioration` Les fichiers multimédias audio/vidéo dans le gestionnaire de fichiers prennent en charge la visualisation des informations de base et des informations de MediaInfo
* `Amélioration` Exclusion de LeakCanary des versions publiées pour réduire la taille des paquets
* `Amélioration` Tous les commentaires en anglais dans le code source du projet sont accompagnés de traductions en chinois simplifié pour améliorer la lisibilité
* `Amélioration` README et CHANGELOG prennent en charge plusieurs langues (Généré automatiquement par script)
* `Amélioration` Améliorer l'adaptabilité de la version du script de construction Gradle
* `Dépendance` Inclure la version 2.3.1 de MIME Util
* `Dépendance` Inclure la version 12.6 de Toaster
* `Dépendance` Ajout de EasyWindow (for Toaster) version 10.3
* `Dépendance` Mettre à niveau la version 8.5 de Gradle -> 8.11.1
* `Dépendance` Mettre à niveau la version 1.7.15-SNAPSHOT de Rhino -> 1.8.0-SNAPSHOT
* `Dépendance` Mettre à niveau la version 1.10.0 d'Android Material -> 1.12.0
* `Dépendance` Mettre à niveau la version 1.7.0 d'AndroidX Annotation -> 1.9.1
* `Dépendance` Mettre à niveau la version 1.6.1 d'AndroidX AppCompat -> 1.7.0
* `Dépendance` Mettre à niveau la version 1.8.0 d'AndroidX WebKit -> 1.12.1
* `Dépendance` Mise à niveau de Apache Commons Lang3 version 3.13.0 -> 3.16.0
* `Dépendance` Mettre à niveau la version 1.2.4 de ARSCLib -> 1.3.1
* `Dépendance` Mettre à niveau la version 2.10.1 de Gson -> 2.11.0
* `Dépendance` Mettre à niveau la version 2.13.3 de Jackson DataBind -> 2.13.4.2
* `Dépendance` Mettre à niveau la version 2.12.5 de Joda Time -> 2.12.7
* `Dépendance` Mettre à niveau la version 2.12 de LeakCanary -> 2.14
* `Dépendance` Mettre à niveau la version 17.2.0 de MLKit Barcode Scanning -> 17.3.0
* `Dépendance` Mettre à niveau la version 16.0.0 de MLKit Text Recognition Chinese -> 16.0.1
* `Dépendance` Mettre à niveau la version 2.9.0 de Retrofit2 Converter Gson -> 2.11.0
* `Dépendance` Mettre à niveau la version 2.9.0 de Retrofit2 Retrofit -> 2.11.0
* `Dépendance` Mettre à niveau la version 2.0.3 de Desugar JDK Libs -> 2.0.4
* `Dépendance` Mettre à niveau la version 1.5.2 de Test Runner -> 1.6.2
* `Dépendance` Mise à niveau de JUnit Jupiter version 5.10.0 -> 5.10.3
* `Dépendance` Réduire la version 5.0.0-alpha.11 d'OkHttp3 -> 4.12.0

# v6.5.0

###### 2023/12/02

* `Fonctionnalité` Module opencc, pour convertir le chinois simplifié/traditionnel et le vocabulaire régional (voir Documentation du projet > [Conversion du chinois](https://supermonster003.github.io/AutoJs6-Documentation/#/opencc)) (Ref to [LZX284](https://github.com/SuperMonster003/AutoJs6/pull/187/files#diff-8cff73265af19c059547b76aca8882cbaa3209291406f52df1dafbbc78e80c46R268))
* `Fonctionnalité` Ajout des méthodes [plus](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType?id=m-plus) et [append](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType?id=m-append) pour UiSelector _[`issue #115`](https://github.com/SuperMonster003/AutoJs6/issues/115)_
* `Fonctionnalité` La page de configuration de packaging prend maintenant en charge le filtrage des ABI et des bibliotheques (Ref to [AutoX](https://github.com/kkevsekk1/AutoX)) _[`issue #189`](https://github.com/SuperMonster003/AutoJs6/issues/189)_
* `Correction` Problème de taille de fichier anormalement volumineux lors du packaging de l'application (Réf à [AutoX](https://github.com/kkevsekk1/AutoX) / [LZX284](https://github.com/SuperMonster003/AutoJs6/pull/187/files#diff-d932ac49867d4610f8eeb21b59306e8e923d016cbca192b254caebd829198856R61)) _[`issue #176`](https://github.com/SuperMonster003/AutoJs6/issues/176)_
* `Correction` Problème d'affichage de certains messages d'exception lors du packaging de l'application
* `Correction` Correction d'un probleme ou une icone vide pouvait s'afficher apres la selection de l'icone de l'application dans la page de configuration de packaging
* `Correction` Des applications empaquetées contenant ML Kit OCR pouvaient rencontrer une exception de contexte non initialisé
* `Correction` Problème d'inefficacité des méthodes ocr.recognizeText/detect
* `Correction` Problème de langage d'affichage incohérent avec le paramètre de l'application dans certains textes (comme la page des logs)
* `Correction` Problème de débordement de texte sur certains appareils avec le service de réutilisation activé
* `Correction` Problème de fermeture automatique du service d'accessibilité sans notification sur certains appareils _[`issue #181`](https://github.com/SuperMonster003/AutoJs6/issues/181)_
* `Correction` Problème de crash de l'application causé par les boutons physiques du matériel avec le service d'accessibilité activé sur certains appareils (correctif partiel) _[`issue #183`](https://github.com/SuperMonster003/AutoJs6/issues/183)_ _[`issue #186`](https://github.com/SuperMonster003/AutoJs6/issues/186#issuecomment-1817307790)_
* `Correction` Problème de dysfonctionnement de la fonctionnalité pickup après avoir redémarré le service d'accessibilité avec auto(true) (correctif partiel) _[`issue #184`](https://github.com/SuperMonster003/AutoJs6/issues/184)_
* `Correction` Problème d'inutilisation du service d'accessibilité sur Android 7.x
* `Correction` Problème de crash potentiel de l'application lors de la création de fenêtres flottantes avec le module floaty (correctif partiel)
* `Correction` Problème d'utilisation des paramètres abrégés dans app.startActivity _[`issue #182`](https://github.com/SuperMonster003/AutoJs6/issues/182)_ _[`issue #188`](https://github.com/SuperMonster003/AutoJs6/issues/188)_
* `Correction` Problème de conflit de nommage entre les classes importées avec importClass et les variables globales _[`issue #185`](https://github.com/SuperMonster003/AutoJs6/issues/185)_
* `Correction` Problème potentiel d'utilisation des méthodes runtime.loadJar/loadDex sur Android 14 (correctif partiel)
* `Correction` Problème d'inutilisation des "layout bounds" et "layout hierarchy" sur le panneau de configuration rapide dans le système Android _[`issue #193`](https://github.com/SuperMonster003/AutoJs6/issues/193)_
* `Correction` Problème potentiel d'ANR ([Application Not Responding](https://developer.android.com/topic/performance/vitals/anr)) causé par la fonctionnalité de vérification automatique des mises à jour (correctif partiel) _[`issue #186`](https://github.com/SuperMonster003/AutoJs6/issues/186)_
* `Correction` Problème de retour à la page de chemin de travail après un clic sur le bouton "retour" dans le gestionnaire de fichiers _[`issue #129`](https://github.com/SuperMonster003/AutoJs6/issues/129)_
* `Correction` Problème de non-affichage du bouton de remplacement lors de l'utilisation de la fonctionnalité de remplacement dans l'éditeur de code
* `Correction` Problème potentiel de crash de l'application lors de la suppression longue dans l'éditeur de code (correctif partiel)
* `Correction` Problème de non-affichage du panneau de fonctions de module sur un clic sur le bouton fx dans l'éditeur de code
* `Correction` Problème de débordement de noms de fonctions sur le panneau de fonctions de module dans l'éditeur de code
* `Amélioration` Le panneau de fonctions rapides du module d'édition de code s'adapte au mode nuit
* `Amélioration` La page de démarrage de l'application emballée s'adapte au mode nuit et la disposition des icônes d'application est ajustée
* `Amélioration` La page de configuration de packaging prend maintenant en charge la touche ENTER du clavier virtuel pour deplacer le focus du curseur
* `Amélioration` La page de configuration de packaging permet maintenant d'appuyer sur les titres ABI et les titres de bibliotheque pour basculer l'etat de selection globale
* `Amélioration` La page de configuration de packaging utilise maintenant une selection ABI par defaut plus intelligente et ajoute des indications pour les options indisponibles
* `Amélioration` Le menu contextuel du gestionnaire de fichiers pour les dossiers ajoute une option d'emballage d'application
* `Amélioration` Le gestionnaire de fichiers adapte les menus selon le type et les caractéristiques des fichiers et dossiers
* `Amélioration` Lorsque les services d'accessibilité sont activés mais dysfonctionnent, un état anormal se reflète dans le commutateur du tiroir de la page d'accueil d'AutoJs6
* `Amélioration` Ajout d'informations détaillées de pile aux messages d'erreur affichés par la console
* `Dépendance` Ajout de ARSCLib version 1.2.4
* `Dépendance` Ajout de Flexbox version 3.0.0
* `Dépendance` Ajout de Android OpenCC version 1.2.0
* `Dépendance` Mise à jour de Gradle version 8.5-rc-1 -> 8.5

# v6.4.2

###### 2023/11/15

* `Fonctionnalité` La méthode dialogs.build prend en charge le paramètre d'option inputSingleLine
* `Fonctionnalité` Méthode console.setTouchable, pour définir si la console flottante reçoit les interactions tactiles _[`issue #122`](https://github.com/SuperMonster003/AutoJs6/issues/122)_
* `Correction` Certaines méthodes ocr ne reconnaissaient pas le paramètre de région _[`issue #162`](https://github.com/SuperMonster003/AutoJs6/issues/162)_ _[`issue #175`](https://github.com/SuperMonster003/AutoJs6/issues/175)_
* `Correction` Problème de récupération des détails de la version lors de la découverte d'une nouvelle version sur Android 7.x
* `Correction` Problème de crash de l'application lors de la demande de permissions de capture d'écran sur Android 14
* `Correction` Problème de crash potentiel de l'application lors de la commutation rapide de l'option "Floating Button" dans le panneau de navigation du tiroir principal
* `Correction` Problème de persistance du bouton flottant après la fermeture depuis le menu et le redémarrage de l'application
* `Correction` Le changement de langue d'AutoJs6 depuis les paramètres ne prenait pas effet sous Android 13+
* `Correction` Problème de déploiement automatique des ressources OpenCV lors de la première compilation des outils de construction
* `Amélioration` Module de ponts natifs pour améliorer l'efficacité de l'exécution des scripts (Réf à [aiselp](https://github.com/aiselp/AutoX/commit/7c41af6d2b9b36d00440a9c8b7e971d025f98327))
* `Amélioration` Réécriture du code lié aux services d'accessibilité pour améliorer la stabilité des fonctionnalités du service d'accessibilité (expérimental) _[`issue #167`](https://github.com/SuperMonster003/AutoJs6/issues/167)_
* `Amélioration` Format de sortie de l'impression pour UiObject et UiObjectCollection
* `Amélioration` Prompt de mise à niveau pour les versions non conformes de JDK dans l'outil de construction Gradle
* `Dépendance` Mise à jour de Gradle de la version 8.4 à la version 8.5-rc-1
* `Dépendance` Rétrogradation de Commons IO de la version 2.14.0 à la version 2.8.0
* `Dépendance` Rétrogradation de Jackson DataBind de la version 2.14.3 à la version 2.13.3

# v6.4.1

###### 2023/11/02

* `Correction` Problème d'adaptation des outils de construction à des plateformes inconnues (par [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #158`](https://github.com/SuperMonster003/AutoJs6/pull/158)_
* `Correction` Problème de crash potentiel de l'application lors de la sortie du script _[`issue #159`](https://github.com/SuperMonster003/AutoJs6/issues/159)_
* `Correction` Erreur de type de retour pour body.contentType dans le module http _[`issue #142`](https://github.com/SuperMonster003/AutoJs6/issues/142)_
* `Correction` Problème de données incorrectes pour device.width et device.height _[`issue #160`](https://github.com/SuperMonster003/AutoJs6/issues/160)_
* `Correction` Problème de crash potentiel de l'application lors de la suppression longue dans l'éditeur de code (tentative de correction) _[`issue #156`](https://github.com/SuperMonster003/AutoJs6/issues/156)_
* `Correction` Problème de crash potentiel de l'application lors de l'utilisation du sélecteur de texte inversé dans l'éditeur de code
* `Correction` Problème d'affichage des raccourcis pour certains appareils lors d'un appui long sur l'icône de l'application AutoJs6
* `Correction` Problème de réactivité nulle du bouton de confirmation lors du packaging des projets sur certains appareils
* `Correction` Problème d'utilisation de paramètres abrégés dans app.sendBroadcast et app.startActivity
* `Correction` Problème fonctionnel initial lors de l'appel des méthodes comme JsWindow#setPosition du module floaty
* `Amélioration` Ajout des permissions Termux pour supporter les appels Intent pour exécuter des commandes ADB _[`issue #136`](https://github.com/SuperMonster003/AutoJs6/issues/136)_
* `Amélioration` Les objets de réponse du module http permettent des appels répétés à body.string/bytes
* `Amélioration` Support de l'automatisation de build avec GitHub Actions (par [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #158`](https://github.com/SuperMonster003/AutoJs6/pull/158)_
* `Amélioration` Adaptation des outils de construction pour la plateforme Temurin
* `Dépendance` Mise à jour de Gradle de la version 8.4-rc-3 à la version 8.4
* `Dépendance` Mise à jour de Android dx de la version 1.11 à la version 1.14

# v6.4.0

###### 2023/10/30

* `Fonctionnalité` Support du moteur Paddle Lite pour le module ocr (par [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #120`](https://github.com/SuperMonster003/AutoJs6/pull/120)_
* `Fonctionnalité` Support des plugins intégrés et externes pour le packaging (par [LZX284](https://github.com/LZX284)) _[`pr #151`](https://github.com/SuperMonster003/AutoJs6/pull/151)_
* `Fonctionnalité` Module WebSocket, pour la communication WebSocket (voir Documentation du projet > [WebSocket](https://supermonster003.github.io/AutoJs6-Documentation/#/webSocketType))
* `Fonctionnalité` Modules barcode/qrcode, pour reconnaître les codes-barres et codes QR (voir Documentation du projet > [Codes-barres](https://supermonster003.github.io/AutoJs6-Documentation/#/barcode) / [Codes QR](https://supermonster003.github.io/AutoJs6-Documentation/#/qrcode))
* `Fonctionnalité` Module shizuku (voir Documentation > [Shizuku](https://supermonster003.github.io/AutoJs6-Documentation/#/shizuku)) et le commutateur de permissions dans le panneau de navigation de l'accueil
* `Fonctionnalité` Propriétés device.rotation/orientation et similaires, pour obtenir l'orientation de l'écran
* `Fonctionnalité` Support d'accès aux propriétés statiques dans les classes Java internes
* `Fonctionnalité` Changement de langue de l'application depuis les paramètres Android (Android 13+)
* `Fonctionnalité` Activation des [raccourcis d'application](https://developer.android.com/guide/topics/ui/shortcuts?hl=zh-cn) depuis les paramètres ou par appui long sur l'icône, pour ouvrir notamment la documentation et les paramètres
* `Correction` Re-fusion de certaines PR (par [aiselp](https://github.com/aiselp)) pour résoudre certains problèmes d'arrêt anormal des scripts _[`pr #75`](https://github.com/SuperMonster003/AutoJs6/pull/75)_ _[`pr #78`](https://github.com/SuperMonster003/AutoJs6/pull/78)_
* `Correction` Problème d'utilisation des nouvelles APIs AutoJs6 dans les applications packagées (par [LZX284](https://github.com/LZX284)) _[`pr #151`](https://github.com/SuperMonster003/AutoJs6/pull/151)_ _[`issue #149`](https://github.com/SuperMonster003/AutoJs6/issues/149)_
* `Correction` Problème de stylisation des applications packagées en mode nuit
* `Correction` Problème de perte d'informations d'extension de fichier lors de l'enregistrement local via l'extension VSCode
* `Correction` Problème d'exceptions non interceptées dans les projets utilisant des coroutines, causant des crashs de l'application
* `Correction` Problème de persistance de position du bouton flottant après redémarrage ou sortie de l'application
* `Correction` Problème de débordement du bouton flottant hors écran lors de la rotation en paysage _[`issue #90`](https://github.com/SuperMonster003/AutoJs6/issues/90)_
* `Correction` La position et le côté d'écran du bouton flottant n'étaient pas rétablis après plusieurs rotations
* `Correction` Problème de mise à jour des informations de configuration de l'appareil après le changement d'orientation de l'écran _[`issue #153`](https://github.com/SuperMonster003/AutoJs6/issues/153)_
* `Correction` Problème de petite taille des caractères du titre de la barre d'outils lors de la rotation en paysage de l'écran
* `Correction` Problème de disposition compacte des onglets sur l'accueil en mode paysage
* `Correction` Problème d'affichage offensif des messages flottants sur certains appareils
* `Correction` Problème de masquage des messages flottants lorsque plusieurs scripts s'exécutent simultanément _[`issue #67`](https://github.com/SuperMonster003/AutoJs6/issues/67)_
* `Correction` Problème de plantage de l'application lorsque l'analyse de la mise en page via la diffusion échoue
* `Correction` Problème de non détection d'évènements pour les instances créées après la première instance de WebSocket
* `Correction` Annulation de la redirection globale importPackage pour éviter des erreurs d'importation dans certains scopes _[`issue #88`](https://github.com/SuperMonster003/AutoJs6/issues/88)_
* `Correction` La copie ou l'exportation depuis la page des journaux pouvait faire planter l'application
* `Amélioration` Renommage de l'exportation des journaux en envoi et nouvelle implémentation d'une véritable exportation
* `Amélioration` L'envoi des journaux tronque automatiquement un nombre excessif d'entrées et le signale
* `Amélioration` Le module ocr est compatible avec les moteurs ML Kit et Paddle Lite (voir Documentation du projet > [Reconnaissance optique de caractères](https://supermonster003.github.io/AutoJs6-Documentation/#/ocr?id=p-mode))
* `Amélioration` Augmentation du taux de succès de lancement automatique du service d'accessibilité
* `Amélioration` Migration du traitement des annotations Kotlin de kapt à KSP
* `Amélioration` Les outils de construction prennent en charge IntelliJ IDEA EAP
* `Amélioration` Adaptation des outils de construction Java pour éviter les problèmes de "version invalide"
* `Amélioration` Optimisation de la logique de rétrogradation et capacité de prédiction des versions pour IDE et plugins
* `Amélioration` Adaptation de l'extension VSCode 1.0.7
* `Dépendance` Ajout de Rikka Shizuku version 13.1.5
* `Dépendance` Ajout de MLKit Barcode Scanning version 17.2.0
* `Dépendance` Mise à jour de Android SDK de la version 33 à la version 34
* `Dépendance` Mise à jour de OpenCV version 4.5.5 à 4.8.0 (Réf à [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `Dépendance` Mise à jour de Gradle de la version 8.3-rc-1 à 8.4-rc-3
* `Dépendance` Mise à jour de Apache Commons Lang3 de la version 3.12.0 à la version 3.13.0
* `Dépendance` Mise à jour de Glide de la version 4.15.1 à 4.16.0
* `Dépendance` Mise à jour de Android Analytics de la version 14.3.0 à 14.4.0
* `Dépendance` Mise à jour de AndroidX WebKit de la version 1.7.0 à 1.8.0
* `Dépendance` Mise à jour de AndroidX Preference de la version 1.2.0 à 1.2.1
* `Dépendance` Mise à jour de AndroidX Annotation de la version 1.6.0 à 1.7.0
* `Dépendance` Mise à niveau de AndroidX RecyclerView version 1.3.0 -> 1.3.2
* `Dépendance` Mise à jour de Android Material de la version 1.9.0 à 1.10.0
* `Dépendance` Mise à jour de AndroidX AppCompat de la version 1.4.2 à 1.6.1
* `Dépendance` Mise à jour de Commons IO de la version 2.8.0 à 2.14.0
* `Dépendance` Mise à jour de Jackson DataBind de la version 2.13.3 à 2.14.3
* `Dépendance` Suppression de Zeugma Solutions LocaleHelper version 1.5.1

# v6.3.3

###### 2023/07/21

* `Fonctionnalité` Prise en charge des commentaires de code dans l'éditeur (by [little-alei](https://github.com/little-alei)) _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_
* `Fonctionnalité` Propriété auto.stateListener, pour surveiller l'état de connexion du service d'accessibilité (by [little-alei](https://github.com/little-alei)) _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_
* `Fonctionnalité` Méthodes UiObject#nextSibling/lastChild/offset et similaires, pour naviguer entre les composants (voir Documentation du projet > [Noeuds de composants](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType))
* `Correction` Problème de l'extension VSCode lors de l'analyse des scripts avec une longueur de caractères de plus de quatre chiffres décimaux _[`issue #91`](https://github.com/SuperMonster003/AutoJs6/issues/91)_ _[`issue #93`](https://github.com/SuperMonster003/AutoJs6/issues/93)_ _[`issue #100`](https://github.com/SuperMonster003/AutoJs6/issues/100)_ _[`issue #109`](https://github.com/SuperMonster003/AutoJs6/issues/109)_
* `Correction` Le plugin VSCode ne pouvait pas enregistrer correctement les fichiers _[`issue #92`](https://github.com/SuperMonster003/AutoJs6/issues/92)_ _[`issue #94`](https://github.com/SuperMonster003/AutoJs6/issues/94)_
* `Correction` Problème de non-navigation vers la page "Gestion des services d'accessibilité" après clic sur l'élément de menu du bouton flottant
* `Correction` Problème de perte de la méthode runtime.requestPermissions _[`issue #104`](https://github.com/SuperMonster003/AutoJs6/issues/104)_
* `Correction` Problème de non-support du paramètre MainThreadProxy pour events.emitter _[`issue #103`](https://github.com/SuperMonster003/AutoJs6/issues/103)_
* `Correction` Problème lors de l'édition de code dans _[`pr #78`](https://github.com/SuperMonster003/AutoJs6/pull/78)_
* `Correction` Problème de surcharge de la pile d'appels ClassLoader lors de l'utilisation de JavaAdapter _[`issue #99`](https://github.com/SuperMonster003/AutoJs6/issues/99)_ _[`issue #110`](https://github.com/SuperMonster003/AutoJs6/issues/110)_
* `Amélioration` Ajustement du scope des modules (par [aiselp](https://github.com/aiselp)) _[`pr #75`](https://github.com/SuperMonster003/AutoJs6/pull/75)_ _[`pr #78`](https://github.com/SuperMonster003/AutoJs6/pull/78)_
* `Amélioration` Suppression de la vérification de signature au démarrage de l'application en version de distribution (par [LZX284](https://github.com/LZX284)) _[`pr #81`](https://github.com/SuperMonster003/AutoJs6/pull/81)_
* `Amélioration` Amélioration de la fonctionnalité de commentaire de code dans l'éditeur sur la base de _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_
* `Amélioration` Ajout d'éléments de menu pour commentaire de code dans l'éditeur sur la base de _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_
* `Amélioration` Adaptation de l'extension VSCode 1.0.6
* `Amélioration` Support du paramètre de niveau pour la méthode UiObject#parent (voir documentation > [Nœud de contrôles](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType))
* `Dépendance` Mise à jour de Gradle de la version 8.2 à la version 8.3-rc-1

# v6.3.2

###### 2023/07/06

* `Fonctionnalité` Module crypto, pour chiffrer et déchiffrer des données (voir Documentation du projet > [Chiffrement](https://supermonster003.github.io/AutoJs6-Documentation/#/crypto)) _[`issue #70`](https://github.com/SuperMonster003/AutoJs6/issues/70)_
* `Fonctionnalité` Composants textswitcher/viewswitcher/viewflipper/numberpicker/video/search et similaires en mode UI
* `Fonctionnalité` Copie et exportation des journaux dans la page des journaux _[`issue #76`](https://github.com/SuperMonster003/AutoJs6/issues/76)_
* `Fonctionnalité` Le mode client ajoute une fonction d'historique des adresses IP
* `Correction` Problème où le mode client ne peut pas afficher l'adresse IP après une connexion automatique ou une activation automatique du mode serveur
* `Correction` Problème où la connexion se perd et ne peut pas se reconnecter après le changement de langue ou le passage en mode nuit en mode client/serveur
* `Correction` Problème empêchant l'utilisation d'un port personnalisé lors de la saisie de l'adresse cible en mode client
* `Correction` Problème où certains caractères peuvent provoquer un crash d'AutoJs6 lors de la saisie de l'adresse cible en mode client
* `Correction` Problème de défaillance de certaines commandes à distance du plugin VSCode (tentative de correction)
* `Correction` Problème où les détails de la version ne peuvent pas être obtenus lors de la détection d'une nouvelle version sur Android 7.x
* `Correction` Problème où images.pixel ne peut pas obtenir la valeur des pixels de la capture d'écran du service d'accessibilité _[`issue #73`](https://github.com/SuperMonster003/AutoJs6/issues/73)_
* `Correction` Problème où les propriétés prédéfinies des contrôles natifs Android (commençant par une majuscule) ne peuvent pas être utilisées en mode UI
* `Correction` Problème où lors du chargement de plusieurs fichiers avec runtime.loadDex/loadJar, seul le premier fichier est pris en compte _[`issue #88`](https://github.com/SuperMonster003/AutoJs6/issues/88)_
* `Correction` Problème où seules les icônes de la documentation s'affichent sur certains appareils après l'installation de l'application (tentative de correction) _[`issue #85`](https://github.com/SuperMonster003/AutoJs6/issues/85)_
* `Amélioration` Adaptation pour le plugin VSCode 1.0.5
* `Amélioration` Affichage de l'adresse IP cible dans le sous-titre du tiroir de la page d'accueil lorsqu'une connexion client est en cours
* `Amélioration` Messages d'erreur pour les entrées non valides lors de la saisie de l'adresse cible en mode client
* `Amélioration` Support de la connexion via la touche Entrée du clavier virtuel en mode client
* `Amélioration` Maintien de l'état actif du mode serveur après activation (sauf désactivation manuelle ou arrêt du processus de l'application) _[`issue #64`](https://github.com/SuperMonster003/AutoJs6/issues/64#issuecomment-1596990158)_
* `Amélioration` Détection bidirectionnelle des versions entre AutoJs6 et le plugin VSCode et affichage des résultats anormaux _[`issue #89`](https://github.com/SuperMonster003/AutoJs6/issues/89)_
* `Amélioration` Support du module cheerio (Réf. à [aiselp](https://github.com/aiselp/AutoX/commit/7176f5ad52d6904383024fb700bf19af75e22903)) _[`issue #65`](https://github.com/SuperMonster003/AutoJs6/issues/65)_
* `Amélioration` Les instances JsWebSocket permettent de reconstruire l'instance et d'établir une connexion avec rebuild _[`issue #69`](https://github.com/SuperMonster003/AutoJs6/issues/69)_
* `Amélioration` Le module base64 prend en charge le codage et le décodage des tableaux de nombres et des tableaux d'octets Java
* `Amélioration` Ajout du support de JavaMail pour Android _[`issue #71`](https://github.com/SuperMonster003/AutoJs6/issues/71)_
* `Amélioration` Utilisation du type de données Blob pour obtenir des informations de mise à jour de version afin d'améliorer la compatibilité avec les réseaux sans proxy
* `Amélioration` Ajout de l'autorisation de lecture des messages SMS (android.permission.READ_SMS) (désactivée par défaut)
* `Amélioration` Implémentation de la méthode findMultiColors (par [LYS86](https://github.com/LYS86)) _[`pr #72`](https://github.com/SuperMonster003/AutoJs6/pull/72)_
* `Amélioration` Support du chargement de plusieurs fichiers ou de tout un répertoire avec runtime.loadDex/loadJar/load
* `Dépendance` Mise à jour de LeakCanary version 2.11 -> 2.12
* `Dépendance` Mise à jour de Android Analytics version 14.2.0 -> 14.3.0
* `Dépendance` Mise à jour de Gradle version 8.2-milestone-1 -> 8.2

# v6.3.1

###### 2023/05/26

* `Fonctionnalité` Autorisation de notification de publication et interrupteur dans le tiroir d'accueil _[`issue #55`](https://github.com/SuperMonster003/AutoJs6/issues/55)_
* `Fonctionnalité` Support de l'analyse de la mise en page Android simple en mode UI (voir Code d'exemple > Mise en page > Mise en page Android simple)
* `Fonctionnalité` Composants console/imagebutton/ratingbar/switch/textclock/togglebutton et similaires en mode UI
* `Fonctionnalité` Support du type [OmniColor](https://supermonster003.github.io/AutoJs6-Documentation/#/omniTypes?id=omnicolor) pour les valeurs de couleur des contrôles en mode UI (ex. color="orange")
* `Fonctionnalité` Pleine compatibilité des contrôles avec la méthode attr pour définir les propriétés des contrôles en mode UI (ex. ui.text.attr('color', 'blue'))
* `Fonctionnalité` Support des valeurs de propriété booléennes sous forme abrégée (ex. clickable="true" peut être abrégé en clickable ou isClickable)
* `Fonctionnalité` Support des propriétés booléennes isColored et isBorderless pour les contrôles button
* `Fonctionnalité` Méthode console.resetGlobalLogConfig, pour réinitialiser la configuration globale des journaux
* `Fonctionnalité` Méthode web.newWebSocket, pour créer des instances WebSocket (voir Documentation du projet > [Web](https://supermonster003.github.io/AutoJs6-Documentation/#/web?id=m-newwebsocket))
* `Correction` Problème de tri des dossiers dans le gestionnaire de fichiers
* `Correction` Problème où la fenêtre flottante du module floaty ne peut pas ajuster le style et la position _[`issue #60`](https://github.com/SuperMonster003/AutoJs6/issues/60)_
* `Correction` Problème de chevauchement de la fenêtre flottante du module floaty avec la barre d'état du système
* `Correction` Problème de fonctionnement de la méthode http.postMultipart _[`issue #56`](https://github.com/SuperMonster003/AutoJs6/issues/56)_
* `Correction` Problème où aucun script ne peut s'exécuter sous Android 7.x _[`issue #61`](https://github.com/SuperMonster003/AutoJs6/issues/61)_
* `Correction` Problème de construction du projet en l'absence du fichier sign.property
* `Correction` Problème de crash potentiel d'AutoJs6 en arrière-plan en l'absence d'autorisation de notification de premier plan (API >= 33)
* `Correction` Problème où après avoir appelé la méthode console.show, le bouton FAB de la fenêtre de journalisation ne peut pas effacer les journaux
* `Correction` Exception de pointeur nul prototype lors du débogage dans l'éditeur de scripts
* `Correction` Problème où l'éditeur de scripts exécute des scripts dans un dossier temporaire au lieu de les enregistrer et les exécuter à l'emplacement d'origine
* `Correction` Problème où les contrôles d'analyse de mise en page ne montrent pas correctement les noms de contrôle en cas de profondeur excessive _[`issue #46`](https://github.com/SuperMonster003/AutoJs6/issues/46)_
* `Amélioration` Ajout d'un bouton de sortie dans la fenêtre flottante d'analyse de la mise en page _[`issue #63`](https://github.com/SuperMonster003/AutoJs6/issues/63)_
* `Amélioration` Abrécurité des chemins de scripts absolus pour réduire la longueur du texte et augmenter la lisibilité
* `Amélioration` Remplacement de Error par Exception pour éviter les crashs d'application en cas d'erreur
* `Amélioration` Migration de la méthode de liaison de vue (View) avec ButterKnife vers View Binding _[`issue #48`](https://github.com/SuperMonster003/AutoJs6/issues/48)_
* `Amélioration` Redémarrage automatique du mode serveur à l'ouverture de l'application après une fermeture anormale _[`issue #64`](https://github.com/SuperMonster003/AutoJs6/issues/64)_
* `Amélioration` Reconnexion automatique en mode client avec la dernière adresse historique après une fermeture anormale à l'ouverture de l'application
* `Dépendance` Mise à jour de LeakCanary version 2.10 -> 2.11
* `Dépendance` Mise à jour de Android Material version 1.8.0 -> 1.9.0
* `Dépendance` Mise à jour de AndroidX WebKit version 1.6.1 -> 1.7.0
* `Dépendance` Mise à jour de OkHttp3 version 3.10.0 -> 5.0.0-alpha.9 -> 5.0.0-alpha.11
* `Dépendance` Mise à jour de MLKit Text Recognition Chinese version 16.0.0-beta6 -> 16.0.0

# v6.3.0

###### 2023/04/29

* `Fonctionnalité` Module ocr, pour la reconnaissance optique de caractères (voir Documentation du projet > [Reconnaissance optique de caractères](https://supermonster003.github.io/AutoJs6-Documentation/#/ocr)) _[`issue #8`](https://github.com/SuperMonster003/AutoJs6/issues/8)_
* `Fonctionnalité` Module notice, pour envoyer des notifications (voir Documentation du projet > [Notifications](https://supermonster003.github.io/AutoJs6-Documentation/#/notice))
* `Fonctionnalité` Module s13n, pour normaliser les données (voir Documentation du projet > [Normalisation](https://supermonster003.github.io/AutoJs6-Documentation/#/s13n))
* `Fonctionnalité` Classe Color, pour créer et manipuler des objets couleur (voir Documentation du projet > [Classe Color](https://supermonster003.github.io/AutoJs6-Documentation/#/colorType))
* `Fonctionnalité` Méthode colors.setPaintColor, pour définir la couleur du pinceau android.graphics.Paint (voir Documentation du projet > [Couleurs](https://supermonster003.github.io/AutoJs6-Documentation/#/color?id=m-setpaintcolor))
* `Fonctionnalité` Fonction et réglage pour garder l'écran allumé pendant l'exécution de l'application au premier plan
* `Fonctionnalité` Lanceur de documentation indépendant, pour lire la documentation de l'application (affichable ou masquable dans les paramètres)
* `Correction` Problème dans la méthode colors.toString
* `Correction` Problème de valeurs de constantes de couleur erronées dans colors.material
* `Correction` Problème d'ajout automatique du préfixe de protocole dans la méthode app.openUrl
* `Correction` Comportement anormal des méthodes app.viewFile/editFile si le fichier correspondant n'existe pas
* `Correction` Problème avec la fonction de rappel de la méthode pickup
* `Correction` Problème où les sélecteurs bounds/boundsInside/boundsContains ne peuvent pas filtrer correctement les rectangles nuls (par exemple, rectangles inversés) _[`issue #49`](https://github.com/SuperMonster003/AutoJs6/issues/49)_
* `Correction` Problème de service d'accessibilité avec des erreurs de service fréquentes (tentative de correction)
* `Correction` Problème où l'information bounds des contrôles affichée dans l'analyse de mise en page remplace les signes négatifs par des virgules
* `Correction` Problème où l'application crash après changement de thème ou de langue en cliquant ou appuyant longuement sur le tag de document de la page d'accueil
* `Correction` Problème de tremblement lors de l'ajustement de la taille de la police par zoom à deux doigts dans l'éditeur de texte
* `Correction` Problème de téléchargement de certains dépôts dans les scripts de construction (tous intégrés) _[`issue #40`](https://github.com/SuperMonster003/AutoJs6/issues/40)_
* `Correction` Problème de plugin d'action de Tasker ne pouvant pas ajouter d'actions AutoJs6 (tentative de correction) _[`issue #41`](https://github.com/SuperMonster003/AutoJs6/issues/41)_
* `Correction` Problème de ButterKnife ne pouvant pas résoudre les identifiants de ressources avec les versions récentes de JDK _[`issue #48`](https://github.com/SuperMonster003/AutoJs6/issues/48)_
* `Correction` Problème d'utilisation incorrecte du paramètre de taille dans la méthode images.medianBlur
* `Correction` Problème d'affichage complet des noms de scripts dans le module engines perdant le point entre le nom et l'extension de fichier
* `Correction` Problème potentiel de calcul incorrect dans l'algorithme de détection de distance RGB pondéré (tentative de correction)
* `Correction` Problème où les méthodes liées aux fenêtres flottantes du module console ne peuvent pas être appelées avant la méthode show
* `Correction` Problème où certaines méthodes, comme console.setSize, peuvent ne pas fonctionner _[`issue #50`](https://github.com/SuperMonster003/AutoJs6/issues/50)_
* `Correction` Problème où les propriétés minDate et maxDate du contrôle de sélection de date en mode UI ne parviennent pas à analyser correctement les dates
* `Correction` Problème de duplication de tâches en cours d'exécution lors de la commutation rapide vers l'onglet "Tâches" de la page d'accueil après le lancement d'un script
* `Correction` L'état de la page du gestionnaire de fichiers pouvait être réinitialisé au retour d'une autre page _[`issue #52`](https://github.com/SuperMonster003/AutoJs6/issues/52)_
* `Correction` L'état du tri du gestionnaire de fichiers ne correspondait pas à l'icône affichée
* `Amélioration` Affichage des dates de modification des fichiers et dossiers dans le gestionnaire de fichiers
* `Amélioration` Mémorisation du type de tri dans le gestionnaire de fichiers
* `Amélioration` Ajout de sections sur la compilation et construction du projet et sur les outils d'aide au développement des scripts dans README.md _[`issue #33`](https://github.com/SuperMonster003/AutoJs6/issues/33)_
* `Amélioration` Support de la réduction proactive de la version JDK dans les scripts de construction Gradle en cas de besoin
* `Amélioration` Support de la sélection automatique de la version appropriée des outils de construction selon le type et la version de la plateforme dans les scripts de construction Gradle (dans la mesure du possible)
* `Amélioration` Support d'autres formats pour le paramètre d'option de région dans les méthodes du module images (voir documentation du projet > [Types Omnipotents](https://supermonster003.github.io/AutoJs6-Documentation/#/omniTypes?id=omniregion))
* `Amélioration` Support de pages abrégées additionnelles (comme pref/homepage/docs/about) pour app.startActivity
* `Amélioration` Ancrage des méthodes globales du module web au module lui-même pour améliorer l'utilisabilité (voir documentation du projet > [Web](https://supermonster003.github.io/AutoJs6-Documentation/#/web))
* `Amélioration` Support par la méthode web.newInjectableWebView des options de configuration WebView par défaut pour une meilleure fonctionnalité
* `Amélioration` Ajout de plusieurs méthodes de conversion et utilitaires dans le module colors, ajout de constantes statiques supplémentaires et de noms de couleurs pouvant être directement utilisés comme paramètres
* `Amélioration` Plusieurs méthodes de style de la console flottante dans le module console, avec configuration unifiée par le constructeur build
* `Amélioration` Déplacement de la console flottante en faisant glisser son titre
* `Amélioration` Fermeture différée automatique de la console flottante après la fin du script
* `Amélioration` Ajustement de la taille de police par pincement à deux doigts dans la console flottante et sa fenêtre Activity
* `Amélioration` Support du paramètre d'option de délai d'attente (timeout) pour les méthodes liées au module http
* `Dépendance` Intégration de la version localisée 1.0.3 de Auto.js APK Builder
* `Dépendance` Intégration de la version localisée 1.1 de MultiLevelListView
* `Dépendance` Intégration de la version localisée 1.1.5 de Settings Compat
* `Dépendance` Intégration de la version localisée 0.31 de Enhanced Floaty
* `Dépendance` Ajout du MLKit Text Recognition Chinese version 16.0.0-beta6
* `Dépendance` Mise à jour de Gradle version 8.0-rc-1 -> 8.2-milestone-1
* `Dépendance` Mise à jour de Android Material version 1.7.0 -> 1.8.0
* `Dépendance` Mise à jour de Glide version 4.14.2 -> 4.15.1
* `Dépendance` Mise à jour de Joda Time version 2.12.2 -> 2.12.5
* `Dépendance` Mise à jour de Android Analytics version 14.0.0 -> 14.2.0
* `Dépendance` Mise à jour de AndroidX WebKit version 1.5.0 -> 1.6.1
* `Dépendance` Mise à niveau de AndroidX RecyclerView version 1.2.1 -> 1.3.0
* `Dépendance` Mise à jour de Zip4j version 2.11.2 -> 2.11.5
* `Dépendance` Mise à niveau de JUnit Jupiter version 5.9.2 -> 5.9.3
* `Dépendance` Mise à jour de AndroidX Annotation version 1.5.0 -> 1.6.0
* `Dépendance` Mise à jour de Jackson DataBind version 2.14.1 -> 2.14.2
* `Dépendance` Mise à jour de Desugar JDK Libs version 2.0.0 -> 2.0.3

# v6.2.0

###### 2023/01/21

* `Fonctionnalité` Refonte et réécriture de la documentation du projet (partiellement accomplie)
* `Fonctionnalité` Adaptation multilingue en espagnol/français/russe/arabe/japonais/coréen/anglais/chinois traditionnel et autres langues
* `Fonctionnalité` Ajout d'options de paramétrage du chemin de travail avec sélection de chemin, historique et suggestions intelligentes par défaut
* `Fonctionnalité` Navigation vers les dossiers parents successifs dans le gestionnaire de fichiers (jusqu'au dossier "Stockage interne")
* `Fonctionnalité` Le gestionnaire de fichiers permet de définir n'importe quel répertoire comme chemin de travail par raccourci
* `Fonctionnalité` Possibilité d'ignorer des mises à jour et de gérer les versions ignorées
* `Fonctionnalité` L'éditeur de texte prend en charge le zoom à deux doigts pour ajuster la taille de la police
* `Fonctionnalité` Sélecteur UiSelector#idHex, pour filtrer par identifiant hexadécimal de composant (voir Documentation du projet > [Sélecteurs](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType))
* `Fonctionnalité` Sélecteur UiSelector#action, pour filtrer selon les actions prises en charge par les composants (voir Documentation du projet > [Sélecteurs](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType))
* `Fonctionnalité` Sélecteurs Match tels que UiSelector#xxxMatch, pour la correspondance par expressions régulières (voir Documentation du projet > [Sélecteurs](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType))
* `Fonctionnalité` Sélecteur de récupération UiSelector#pickup, pour obtenir des composants en combinant des conditions (voir Documentation du projet > [Sélecteurs](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType)) _[`issue #22`](https://github.com/SuperMonster003/AutoJs6/issues/22)_
* `Fonctionnalité` Méthode UiObject#detect, pour inspecter les composants (voir Documentation du projet > [Noeuds de composants](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType))
* `Fonctionnalité` Méthode UiObject#compass, pour naviguer entre les composants (voir Documentation du projet > [Noeuds de composants](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType)) _[`issue #23`](https://github.com/SuperMonster003/AutoJs6/issues/23)_
* `Fonctionnalité` Méthode globale wait, pour l'attente conditionnelle (voir Documentation du projet > [Objet global](https://supermonster003.github.io/AutoJs6-Documentation/#/global?id=m-wait))
* `Fonctionnalité` Méthodes globales cX/cY/cYx, pour mettre les coordonnées à l'échelle (voir Documentation du projet > [Objet global](https://supermonster003.github.io/AutoJs6-Documentation/#/global?id=m-cx))
* `Fonctionnalité` Type global App, pour l'énumération des applications (voir Documentation du projet > [Classe d'énumération des applications](https://supermonster003.github.io/AutoJs6-Documentation/#/appType))
* `Fonctionnalité` Module i18n, pour le traitement multilingue JavaScript (basé sur banana-i18n) (voir Documentation du projet > Internationalisation)
* `Correction` Problèmes d'affichage temporaire du texte et défaillances fonctionnelles de certains boutons après un changement de langue
* `Correction` Barre d'outils de projet non affichée lors du démarrage de l'application si le chemin de travail est un projet
* `Correction` Chemin de travail modifié automatiquement après un changement de langue _[`issue #19`](https://github.com/SuperMonster003/AutoJs6/issues/19)_
* `Correction` Retard significatif lors du démarrage des tâches planifiées (tentative de correction) _[`issue #21`](https://github.com/SuperMonster003/AutoJs6/issues/21)_
* `Correction` Problèmes d'utilisation des modules internes lorsque le nom de module JavaScript est redéfini _[`issue #29`](https://github.com/SuperMonster003/AutoJs6/issues/29)_
* `Correction` Impossibilité de réduire automatiquement le panneau de paramètres rapides sur les systèmes Android avancés (tentative de correction) _[`issue #7`](https://github.com/SuperMonster003/AutoJs6/issues/7)_
* `Correction` Chevauchement de certaines pages avec la zone de la barre de notification sur les systèmes Android avancés
* `Correction` Les exemples de réglage de couleur de pinceau ne fonctionnaient pas correctement sous Android 10+
* `Correction` Correction du nom du fichier "Gestion de la musique" en "Gestionnaire de fichiers" et rétablissement de ses fonctions
* `Correction` Problèmes de décalage possible lors de la mise à jour du gestionnaire de fichiers
* `Correction` Erreur de portée dans le module ui causant l'inaccessibilité des propriétés de composants dans certains scripts basés sur l'UI
* `Correction` Risques de perte de contenu enregistré lors de la fermeture de la boîte de dialogue de nom de fichier via un clic extérieur
* `Correction` Problèmes d'affichage hors écran des titres de certaines sections de la documentation
* `Correction` Incapacité de faire défiler horizontalement dans certaines zones d'exemple de code dans la documentation
* `Correction` Défaillances lors de l'actualisation de la page de la documentation et impossibilité d'annuler l'opération (tentative de correction)
* `Correction` Problèmes d'activation du mode nuit à l'installation initiale de l'application
* `Correction` Obligation de forcer le mode nuit au démarrage de l'application si le mode nuit est activé
* `Correction` Ne pas pouvoir activer les couleurs thématiques après l'activation du mode nuit
* `Correction` Éléments de texte indiscernables en mode nuit en raison de la couleur de fond
* `Correction` Problèmes de visibilité des boutons de navigation en mode nuit sur les systèmes Android 7.x
* `Correction` Problèmes d'affichage des textes sur les boutons de fonctionnalité de la page À propos
* `Correction` Chevauchement des textes et des boutons en raison de titres trop longs dans le tiroir principal
* `Correction` Échecs de synchronisation des états d'avertissement après fermeture de la boîte de dialogue dans le tiroir principal
* `Correction` Problèmes de continuité d'affichage de la boîte de dialogue ADB après l'échec de la modification des paramètres de permissions root
* `Correction` Problèmes de permissions root lors de la première instruction à afficher la position du pointeur
* `Correction` Problèmes de mise en page des éléments d'icône dans la page de sélection d'icône
* `Correction` Clignotement possible de l'éditeur de texte au démarrage causé par les paramètres du mode nuit (tentative de correction)
* `Correction` Problèmes de limitations de la taille maximale de la police lors du réglage
* `Correction` Problèmes d'affichage des journaux à la fin de l'exécution du script pour certains systèmes Android
* `Correction` Persistence du bouton flottant après la fermeture via le menu du bouton flottant au redémarrage de l'application
* `Correction` Débordement de l'écran inférieur avec le menu contextuel lors de l'ouverture des éléments de liste lors de l'analyse des couches de disposition
* `Correction` Problèmes de requêtes non fermées pour http.post et autres méthodes similaires
* `Correction` Problèmes de perte des informations du canal alpha dans les résultats de colors.toString lorsque la valeur alpha est 0
* `Amélioration` Redirection des classes publiques de la version Auto.js 4.x pour assurer une compatibilité descendante maximale possible (dans une certaine mesure)
* `Amélioration` Fusionner tous les modules du projet pour éviter d'éventuels problèmes de référence circulaire (supprimer temporairement le module inrt)
* `Amélioration` Migrer la configuration de construction Gradle de Groovy à KTS
* `Amélioration` Ajouter un support multilingue pour les messages d'exception de Rhino
* `Amélioration` L'interrupteur de permissions du tiroir de la page d'accueil ne montre des messages que lorsqu'il est activé
* `Amélioration` La disposition du tiroir de la page d'accueil s'attache directement sous la barre d'état pour éviter les incompatibilités de barre de couleur supérieure
* `Amélioration` Afficher l'adresse IP du périphérique correspondant dans le tiroir de la page d'accueil après que le client et le serveur se sont connectés
* `Amélioration` Compatibilité des fonctions de vérification de mise à jour, téléchargement et avis de mise à jour avec le système Android 7.x
* `Amélioration` Reconcevoir la page des paramètres (migration vers AndroidX)
* `Amélioration` La page des paramètres prend en charge la pression longue sur les options de configuration pour afficher des informations détaillées
* `Amélioration` Option "Suivre le système" pour le mode nuit (Android 9+)
* `Amélioration` Compatibilité de l'écran de démarrage de l'application avec le mode nocturne
* `Amélioration` Ajouter plus d'options de couleurs Material Design au thème de l'application
* `Amélioration` Compatibilité de la couleur du texte indicatif dans la boîte de recherche de la page d'accueil avec le mode nocturne
* `Amélioration` Adaptation au mode nuit des dialogues/textes/FAB/AppBar/éléments de liste et autres composants
* `Amélioration` Ajouter des identifiants numériques aux icônes d'application pour améliorer l'expérience utilisateur avec plusieurs versions open source coexistantes
* `Amélioration` Alléger et adapter les icônes des éléments de liste dans le gestionnaire de fichiers/panneau des tâches à la couleur du thème
* `Amélioration` Compatibilité des pages telles que les documents/paramètres/à propos/couleurs de thème/analyse de mise en page et des menus des boutons flottants avec le mode nocturne
* `Amélioration` Cliquer sur le bouton d'analyse de mise en page du bouton flottant effectue directement l'analyse de la plage de mise en page
* `Amélioration` Le thème de l'analyse de mise en page est adaptable (la fenêtre flottante suit le thème de l'application, le panneau de configuration rapide suit le thème du système)
* `Amélioration` Compatibilité de la disposition des pages avec la disposition RTL (Right-To-Left) dans la mesure du possible
* `Amélioration` Ajouter des effets d'animation des icônes à la page à propos
* `Amélioration` Mise à jour automatique de l'année dans le texte de la déclaration de droits d'auteur sur la page à propos
* `Amélioration` Après l'installation initiale de l'application, déterminer et définir automatiquement un répertoire de travail approprié
* `Amélioration` Désactiver la fonction de zoom à deux doigts sur la page des documents pour éviter une anomalie de l'affichage du contenu
* `Amélioration` Simplifier le nom et le chemin des tâches affichés dans les éléments de liste du panneau des tâches par un chemin relatif
* `Amélioration` Abréger le texte des boutons de l'éditeur de texte pour éviter le débordement du contenu
* `Amélioration` Prise en charge de la restauration de la taille de police par défaut dans la configuration de l'éditeur de texte
* `Amélioration` Améliorer la vitesse de réponse au clic sur le bouton flottant
* `Amélioration` Réorganiser la liste des informations de contrôle de mise en page selon la fréquence d'utilisation potentielle
* `Amélioration` Optimiser le format de sortie automatiquement lors du clic et copie sur les informations de contrôle de mise en page selon le type de sélecteur
* `Amélioration` ui.R et auto.R peuvent obtenir commodément l'ID de ressources d'AutoJs6
* `Amélioration` Lors de la sélection de fichiers à l'aide de la fenêtre flottante, appuyer sur la touche de retour ramène au répertoire supérieur au lieu de fermer directement la fenêtre
* `Amélioration` Prise en charge de la détection de validité numérique et de la conversion automatique des symboles pointillés lors de la saisie d'une adresse en mode client se connectant à l'ordinateur
* `Amélioration` Ajouter une protection contre la réécriture à certains objets globaux et modules intégrés (consultez la documentation du projet > Objets globaux > [Protection contre la réécriture](https://supermonster003.github.io/AutoJs6-Documentation/#/global?id=%e8%a6%86%e5%86%99%e4%bf%9d%e6%8a%a4))
* `Amélioration` importClass et importPackage prennent en charge des paramètres de chaîne et des paramètres de longueur variable
* `Amélioration` ui.run prend en charge l'impression des informations de trace de pile en cas d'exception
* `Amélioration` Les méthodes associées à l'utilisation d'applications dans le module app prennent en charge des paramètres de type App et des paramètres d'alias d'application
* `Amélioration` app.startActivity et autres prennent en charge des paramètres d'option d'URL (voir code d'exemple > Applications > Intention)
* `Amélioration` Les méthodes associées au rappel asynchrone dans le module dialogs prennent en charge l'omission des paramètres pré-remplis
* `Amélioration` Le module device renvoie null au lieu de lancer une exception lorsque l'obtention de l'IMEI ou du numéro de série matériel échoue
* `Amélioration` Augmenter la luminosité du texte dans le journal de la fenêtre flottante affichée par console.show pour améliorer la lisibilité du contenu
* `Amélioration` ImageWrapper#saveTo prend en charge la sauvegarde de fichiers image dans des chemins relatifs
* `Amélioration` Refonte de l'objet global colors et prise en charge des modes HSV/HSL et autres espaces de couleur (voir Documentation du projet > [Couleurs](https://supermonster003.github.io/AutoJs6-Documentation/#/color))
* `Dépendance` Localisation de la version 1.4.3 de Android Job
* `Dépendance` Localisation de Android Plugin Client SDK For Locale version 9.0.0
* `Dépendance` Localisation de la version 1.306 de l'API GitHub
* `Dépendance` Ajout de la version 1.0 de JCIP Annotations
* `Dépendance` Ajout de la version 1.5.0 de AndroidX WebKit
* `Dépendance` Ajout de la version 2.8.0 de Commons IO
* `Dépendance` Ajout de la version 2.0.0 de Desugar JDK Libs
* `Dépendance` Ajout de la version 2.13.3 de Jackson DataBind
* `Dépendance` Ajout de la version 2.1.0 de Jaredrummler Android Device Names
* `Dépendance` Ajout de la version 1.0.6 de Jaredrummler Animated SVG View
* `Dépendance` Remplacement de la version 2.1.7 de Jrummyapps ColorPicker par la version 1.1.0 de Jaredrummler ColorPicker
* `Dépendance` Mise à jour de la version de Android SDK 32 -> 33
* `Dépendance` Mise à jour de la version de Gradle 7.5-rc-1 -> 8.0-rc-1
* `Dépendance` Mise à jour de la version des outils de compilation Gradle 7.4.0-alpha02 -> 8.0.0-alpha09
* `Dépendance` Mise à jour de la version du plugin Kotlin Gradle 1.6.10 -> 1.8.0-RC2
* `Dépendance` Mise à jour de la version de Android Material 1.6.0 -> 1.7.0
* `Dépendance` Mise à jour de la version de AndroidX Annotation 1.3.0 -> 1.5.0
* `Dépendance` Mise à jour de la version de AndroidX AppCompat 1.4.1 -> 1.4.2
* `Dépendance` Mise à jour de la version de Android Analytics 13.3.0 -> 14.0.0
* `Dépendance` Mise à jour de la version de Gson 2.9.0 -> 2.10
* `Dépendance` Mise à jour de la version de Joda Time 2.10.14 -> 2.12.1
* `Dépendance` Mise à jour de la version de Kotlinx Coroutines 1.6.1-native-mt -> 1.6.1
* `Dépendance` Mise à jour de la version d'OkHttp3 3.10.0 -> 5.0.0-alpha.7 -> 5.0.0-alpha.9
* `Dépendance` Mise à jour de la version de Zip4j 2.10.0 -> 2.11.2
* `Dépendance` Mise à jour de la version de Glide 4.13.2 -> 4.14.2
* `Dépendance` Mise à niveau de JUnit Jupiter version 5.9.0 -> 5.9.1

# v6.1.1

###### 2022/05/31

* `Fonctionnalité` Fonction de vérification des mises à jour / téléchargement des mises à jour / notification des mises à jour (voir la page des paramètres) (pas encore supporté pour le système Android 7.x)
* `Correction` Problème de lecture/écriture sur le stockage externe sous Android 10 _[`issue #17`](https://github.com/SuperMonster003/AutoJs6/issues/17)_
* `Correction` Un appui long dans l'éditeur de code pouvait faire planter l'application _[`issue #18`](https://github.com/SuperMonster003/AutoJs6/issues/18)_
* `Correction` Les fonctions "Supprimer la ligne" et "Copier la ligne" du menu d'appui long de l'éditeur étaient inopérantes
* `Correction` Fonction "Coller" absente du menu d'options de l'éditeur de code
* `Amélioration` Conversion de certains messages d'exception en ressources textuelles (en/zh)
* `Amélioration` Réorganisation des boutons de la boîte de dialogue de contenu non enregistré et ajout de la différenciation des couleurs
* `Dépendance` Ajout de GitHub API version 1.306
* `Dépendance` Remplacement de la version 1.0.0 de retrofit2-rxjava2-adapter par la version 2.9.0 d'adapter-rxjava2

# v6.1.0

###### 2022/05/26 - Changement du nom du package, mise à niveau avec prudence

* `Astuce` Modification du nom du package de l'application vers org.autojs.autojs6 pour éviter le conflit avec le nom du package de l'application open source Auto.js
* `Fonctionnalité` Option "Autorisation de projection multimédia" dans le tiroir d'accueil (via Root/ADB) (détection de l'état expérimentale)
* `Fonctionnalité` Affichage des fichiers et dossiers cachés dans le gestionnaire de fichiers (voir Paramètres)
* `Fonctionnalité` Vérification forcée de Root (voir Paramètres et exemples de code)
* `Fonctionnalité` Module autojs, pour obtenir et manipuler les informations relatives à AutoJs6 (voir Exemples de code > AutoJs6)
* `Fonctionnalité` Module tasks, pour gérer les tâches planifiées (voir Exemples de code > Tâches)
* `Fonctionnalité` Méthode console.launch, pour ouvrir la page des journaux
* `Fonctionnalité` Outil util.morseCode, pour traiter le code Morse (voir Exemples de code > Outils > Code Morse)
* `Fonctionnalité` Outil util.versionCodes, pour consulter les informations de version Android (voir Exemples de code > Outils > Consultation des versions Android)
* `Fonctionnalité` Méthodes util.getClass et similaires, pour obtenir les classes Java et leurs noms (voir Exemples de code > Outils > Obtenir les classes et leurs noms)
* `Fonctionnalité` Méthode timers.setIntervalExt, pour l'exécution périodique conditionnelle (voir Exemples de code > Minuteries > Exécution périodique conditionnelle)
* `Fonctionnalité` Méthodes colors.toInt/rgba et similaires, pour convertir les couleurs (voir Exemples de code > Images et couleurs > Conversion élémentaire des couleurs)
* `Fonctionnalité` Méthodes automator.isServiceRunning/ensureService, pour vérifier et garantir la disponibilité du service d'accessibilité
* `Fonctionnalité` Méthodes automator.lockScreen et similaires, pour les opérations d'accessibilité introduites dans Android 9 (voir Exemples de code > Service d'accessibilité > Nouveautés Android 9)
* `Fonctionnalité` Méthodes automator.headsethook et similaires, pour les opérations d'accessibilité introduites dans Android 11 (voir Exemples de code > Service d'accessibilité > Nouveautés Android 11)
* `Fonctionnalité` Méthode automator.captureScreen, pour capturer l'écran via le service d'accessibilité (voir Exemples de code > Service d'accessibilité > Capture d'écran)
* `Fonctionnalité` La méthode dialogs.build prend en charge des paramètres d'option tels que animation, linkify, etc. (voir des exemples de code > Dialogues > Dialogues personnalisés)
* `Correction` Les paramètres d'option inputHint, itemsSelectedIndex, etc. de dialogs.build ne fonctionnent pas correctement
* `Correction` Anomalies des paramètres de rappel dans JsDialog#on('multi_choice')
* `Correction` Problème de retour constant de -1 par UiObject#parent().indexInParent() _[`issue #16`](https://github.com/SuperMonster003/AutoJs6/issues/16)_
* `Correction` Problème de non-exécution des Thenable retournées par Promise.resolve() à la fin du script
* `Correction` Fautes de frappe possibles dans les noms de packages ou classes (boardcast -> broadcast/auojs -> autojs)
* `Correction` La méthode images.requestScreenCapture pouvait faire planter l'application sur les versions Android récentes (API >= 31)
* `Correction` Des appels simultanés à images.requestScreenCapture par plusieurs instances de script pouvaient faire planter l'application
* `Correction` Problème de gel potentiel lors de l'appel à new RootAutomator()
* `Amélioration` RootAutomator ne peut pas être instancié sans permissions Root
* `Amélioration` Refonte de la page "À propos de l'application et du développeur"
* `Amélioration` Refactorisation de tous les modules JavaScript intégrés
* `Amélioration` Refactorisation de tous les scripts Gradle de la construction et ajout d'un script de configuration commun (config.gradle)
* `Amélioration` L'outil de construction Gradle prend en charge la gestion automatique des numéros de version et le nommage automatique des fichiers de construction
* `Amélioration` L'outil de construction Gradle ajoute une tâche pour joindre un résumé CRC32 aux fichiers de construction (appendDigestToReleasedFiles)
* `Amélioration` La méthode shell inscrit les exceptions d'appel dans le résultat retourné au lieu de les lever directement (try/catch inutile)
* `Amélioration` Utilisation de JSON intégré à Rhino à la place de l'ancien module json2
* `Amélioration` La méthode auto.waitFor accepte un paramètre de délai maximal
* `Amélioration` La méthode threads.start accepte des fonctions fléchées en paramètre
* `Amélioration` La méthode console.trace accepte un niveau de journalisation (voir Exemples de code > Console > Afficher la pile d'appels)
* `Amélioration` Utilisation de Material Color pour améliorer la lisibilité des caractères de la console en thèmes normal et nuit
* `Amélioration` La méthode device.vibrate prend en charge des motifs de vibration et le code Morse (voir Exemples de code > Appareil > Motifs de vibration/Vibration Morse)
* `Amélioration` Adaptation des permissions de lecture/écriture du stockage externe aux versions Android ≥ 30
* `Amélioration` Références faibles sauvegardées pour toutes les instances d'ImageWrapper et récupération automatique après fin du script (expérimental)
* `Dépendance` Ajout de la version 3.1.0 de CircleImageView
* `Dépendance` Mise à jour d'Android Analytics de la version 13.1.0 à 13.3.0
* `Dépendance` Mise à jour des outils de construction Gradle de la version 7.3.0-alpha06 à 7.4.0-alpha02
* `Dépendance` Mise à jour d'Android Job de la version 1.4.2 à 1.4.3
* `Dépendance` Mise à jour d'Android Material de la version 1.5.0 à 1.6.0
* `Dépendance` Mise à jour de CrashReport de la version 2.6.6 à 4.0.4
* `Dépendance` Mise à jour de Glide de la version 4.13.1 à 4.13.2
* `Dépendance` Mise à jour de Joda Time de la version 2.10.13 à 2.10.14
* `Dépendance` Mise à jour du plugin Kotlin Gradle de la version 1.6.10 à 1.6.21
* `Dépendance` Mise à jour de Kotlinx Coroutines de la version 1.6.0 à 1.6.1-native-mt
* `Dépendance` Mise à jour de LeakCanary de la version 2.8.1 à 2.9.1
* `Dépendance` Mise à jour d'OkHttp3 de la version 5.0.0-alpha.6 à 5.0.0-alpha.7
* `Dépendance` Mise à jour de Rhino Engine de la version 1.7.14 à 1.7.15-SNAPSHOT
* `Dépendance` Mise à jour de Zip4j de la version 2.9.1 à 2.10.0
* `Dépendance` Suppression de Groovy JSON version 3.0.8
* `Dépendance` Suppression de Kotlin Stdlib JDK7 version 1.6.21

# v6.0.3

###### 2022/03/19

* `Fonctionnalité` Fonction de changement de langue (encore incomplète)
* `Fonctionnalité` Module recorder, pour mesurer le temps (voir Exemples de code > Chronomètres)
* `Fonctionnalité` Activation automatique du service d'accessibilité avec l'autorisation "Modifier les paramètres sécurisés", et interrupteur de réglage correspondant
* `Correction` Problème de non-fermeture automatique du panneau des paramètres rapides après avoir cliqué sur les icônes concernées (tentative de correction) _[`issue #7`](https://github.com/SuperMonster003/AutoJs6/issues/7)_
* `Correction` Problème potentiel de crash d'AutoJs6 lors de l'utilisation de la fonction toast avec le paramètre de forçage d'affichage
* `Correction` Problème potentiel de crash d'AutoJs6 lors de l'envoi de paquets de données incomplets via Socket
* `Amélioration` Activation automatique des services d'accessibilité lors du démarrage ou redémarrage d'AutoJs6 selon les paramètres d'options
* `Amélioration` Tentative d'ouverture automatique des services d'accessibilité lors de l'activation des boutons flottants
* `Amélioration` Complétion des traductions anglaises de tous les fichiers de ressources
* `Amélioration` Ajustement de la disposition du tiroir d'accueil et réduction de l'espacement entre les entrées
* `Amélioration` Ajout de la synchronisation de l'état du commutateur de service en premier plan dans le tiroir principal
* `Amélioration` Synchronisation instantanée de l'état des commutateurs selon les besoins lors de l'ouverture du tiroir principal
* `Amélioration` Ajout de la détection de l'état et des messages de résultat pour l'affichage de la position du pointeur
* `Amélioration` Support des systèmes d'exploitation en 64 bits (référence à [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `Amélioration` Application immédiate des paramètres de transparence des boutons flottants lors de l'initialisation (sans nécessiter un clic supplémentaire pour appliquer la transparence)
* `Amélioration` Ajout de la détection des fichiers de code d'exemple lors de la réinitialisation du contenu des fichiers et fourniture d'un message de résultat
* `Amélioration` Migration de l'adresse de téléchargement des plugins packagés de GitHub vers JsDelivr
* `Dépendance` Ajout de la version 1.5.1 de Zeugma Solutions LocaleHelper
* `Dépendance` Mise à jour de Android SDK de la version 31 à 32
* `Dépendance` Mise à jour de Kotlinx Coroutines de la version 1.6.0-native-mt à 1.6.0
* `Dépendance` Mise à jour de OpenCV de la version 3.4.3 à 4.5.4 puis 4.5.5 (référence à [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `Dépendance` Mise à jour d'OkHttp3 de la version 3.10.0 à 5.0.0-alpha.4 puis 5.0.0-alpha.6
* `Dépendance` Mise à jour des outils de construction Gradle de la version 7.2.0-beta01 à 7.3.0-alpha06
* `Dépendance` Mise à jour d'Auto.js-ApkBuilder de la version 1.0.1 à 1.0.3
* `Dépendance` Mise à jour de Glide Compiler de la version 4.12.0 à 4.13.1
* `Dépendance` Mise à niveau de Gradle version 7.4-rc-2 -> 7.4.1
* `Dépendance` Mise à jour de Gson de la version 2.8.9 à 2.9.0
* `Dépendance` Rétrogradation de la version de Android Material de 1.6.0-alpha02 à 1.5.0

# v6.0.2

###### 2022/02/05

* `Fonctionnalité` Méthode images.bilateralFilter, pour appliquer un filtre bilatéral aux images
* `Correction` Problème où les appels multiples à toast ne font effet qu'au dernier appel
* `Correction` La méthode toast.dismiss pouvait ne pas fonctionner
* `Correction` Problème où le mode client et le mode serveur peuvent ne pas fonctionner correctement
* `Correction` Problème où l'état des commutateurs de mode client et serveur peut ne pas se rafraîchir correctement
* `Correction` Anomalie de l'analyse des éléments textuels en mode UI sous Android 7.x (Réf à [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`issue #4`](https://github.com/SuperMonster003/AutoJs6/issues/4)_ _[`issue #9`](https://github.com/SuperMonster003/AutoJs6/issues/9)_
* `Amélioration` Les exceptions ScriptInterruptedException levées par sleep sont ignorées
* `Dépendance` Ajout de la version 1.0.2 de AndroidX AppCompat (Legacy)
* `Dépendance` Mise à niveau de la version de AndroidX AppCompat de 1.4.0 à 1.4.1
* `Dépendance` Mise à niveau de la version de AndroidX Preference de 1.1.1 à 1.2.0
* `Dépendance` Mise à niveau de la version du moteur Rhino de 1.7.14-SNAPSHOT à 1.7.14
* `Dépendance` Mise à niveau de la version d'OkHttp3 de 3.10.0 à 5.0.0-alpha.3 puis 5.0.0-alpha.4
* `Dépendance` Mise à niveau de la version de Android Material de 1.6.0-alpha01 à 1.6.0-alpha02
* `Dépendance` Mise à niveau de la version des outils de construction Gradle de 7.2.0-alpha06 à 7.2.0-beta01
* `Dépendance` Mise à niveau de Gradle version 7.3.3 -> 7.4-rc-2

# v6.0.1

###### 2022/01/01

* `Fonctionnalité` Support de la connexion du plugin VSCode en mode client (LAN) et serveur (LAN/ADB) (Réf à [Auto.js Pro](https://g.pro.autojs.org/))
* `Fonctionnalité` Module base64, pour l'encodage et le décodage Base64 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Fonctionnalité` Méthodes globales isInteger/isNullish/isObject/isPrimitive/isReference, pour vérifier les types
* `Fonctionnalité` Implémentation de compatibilité Object.getOwnPropertyDescriptors (polyfill)
* `Fonctionnalité` Implémentation de compatibilité Array.prototype.flat (polyfill)
* `Amélioration` La méthode global.sleep accepte des plages aléatoires et des paramètres négatifs
* `Amélioration` La méthode global.toast accepte le réglage de durée, le remplacement forcé et l'opération dismiss
* `Amélioration` Globaliser l'objet de nom de package (okhttp3/androidx/de)
* `Dépendance` Mise à jour de la version de Android Material de 1.5.0-beta01 à 1.6.0-alpha01
* `Dépendance` Mise à jour de la version des outils de construction Gradle de 7.2.0-alpha04 à 7.2.0-alpha06
* `Dépendance` Mise à jour de la version de Kotlinx Coroutines de 1.5.2-native-mt à 1.6.0-native-mt
* `Dépendance` Mise à jour de la version du plugin Gradle Kotlin de 1.6.0 à 1.6.10
* `Dépendance` Mise à niveau de Gradle version 7.3 -> 7.3.3

# v6.0.0

###### 2021/12/01

* `Fonctionnalité` Ajout d'un bouton de redémarrage d'application en bas du tiroir de la page d'accueil
* `Fonctionnalité` Options "Ignorer l'optimisation de la batterie"/"Afficher au-dessus des autres applications" et similaires dans le tiroir d'accueil
* `Correction` Problème d'affichage anormal de la couleur du thème dans certaines zones après l'installation initiale de l'application
* `Correction` Problème empêchant la construction du projet en l'absence du fichier sign.property
* `Correction` Problème d'enregistrement incorrect du mois pour les tâches uniques dans le panneau des tâches programmées
* `Correction` Problème où la couleur des commutateurs de la page des paramètres de l'application ne change pas avec le thème
* `Correction` Problème où les plugins de packaging ne sont pas reconnus et l'adresse de téléchargement des plugins de packaging est invalide
* `Correction` Problème où l'état du commutateur de la permission d'utilisation sur la page d'accueil peut ne pas se synchroniser
* `Correction` Problème potentiel de fuite de mémoire Mat dans TemplateMatching.fastTemplateMatching
* `Amélioration` Amélioration de la compatibilité de ViewUtil.getStatusBarHeight
* `Amélioration` Suppression des modules relatifs à la connexion utilisateur et du placement des mises en page dans le tiroir de la page d'accueil
* `Amélioration` Suppression des onglets Communauté et Marché de l'accueil et amélioration de l'alignement de la disposition
* `Amélioration` Modification de l'état par défaut de certains commutateurs de paramètres
* `Amélioration` Ajout de la date de sortie et optimisation de l'affichage des droits d'auteur sur la page À propos
* `Amélioration` Mise à niveau du module JSON à la version 2017-06-12 et intégration de cycle.js
* `Amélioration` Suppression de la fonction de vérification automatique des mises à jour lors de la mise en avant de l'activité et suppression des boutons associés à la vérification des mises à jour
* `Amélioration` Optimisation de la logique interne du code de AppOpsKt#isOpPermissionGranted
* `Amélioration` Utilisation de ReentrantLock pour améliorer la sécurité dans ResourceMonitor (Réf à [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `Amélioration` Remplacement de JCenter par des dépôts tels que Maven Central
* `Amélioration` Suppression et élimination des fichiers de bibliothèque locale redondants
* `Dépendance` Localisation de la version 2.6.6 de CrashReport
* `Dépendance` Localisation de la version 1.0.0 de MutableTheme
* `Dépendance` Ajout de la version 1.1.1 de AndroidX Preference
* `Dépendance` Ajout de AndroidX SwipeRefreshLayout version 1.1.0
* `Dépendance` Mise à jour de Android SDK de 28 à 30 puis à 31
* `Dépendance` Mise à niveau d'Android Analytics de 7.0.0 à 13.1.0
* `Dépendance` Mise à niveau d'Android Annotations de 4.5.2 à 4.8.0
* `Dépendance` Mise à jour des outils de construction Gradle de 3.2.1 à 4.1.0 puis à 7.0.3 puis à 7.2.0-alpha04
* `Dépendance` Mise à jour de Android Job de 1.2.6 à 1.4.2
* `Dépendance` Mise à niveau de Android Material de 1.1.0-alpha01 à 1.5.0-beta01
* `Dépendance` Mise à jour d'AndroidX MultiDex de 2.0.0 à 2.0.1
* `Dépendance` Mise à jour d'Apache Commons Lang3 de 3.6 à 3.12.0
* `Dépendance` Mise à niveau de AndroidX AppCompat version 1.0.2 -> 1.4.0
* `Dépendance` Mise à niveau du plugin Gradle ButterKnife de 9.0.0-rc2 à 10.2.1 puis 10.2.3
* `Dépendance` Mise à niveau de ColorPicker de 2.1.5 à 2.1.7
* `Dépendance` Mise à niveau d'Espresso Core de 3.1.1-alpha01 à 3.5.0-alpha03
* `Dépendance` Mise à niveau de EventBus version 3.0.0 -> 3.2.0
* `Dépendance` Mise à jour de Glide Compiler de 4.8.0 à 4.12.0
* `Dépendance` Mise à jour de Gradle Build Tool version 29.0.2 -> 30.0.2
* `Dépendance` Mise à niveau de Gradle version 4.10.2 -> 6.5 -> 7.0.2 -> 7.3
* `Dépendance` Mise à jour du plugin Groovy-Json de 3.0.7 à 3.0.8
* `Dépendance` Mise à jour de Gson de 2.8.2 à 2.8.9
* `Dépendance` Mise à jour de Java version 8 -> 11 -> 16
* `Dépendance` Mise à jour de Joda Time de 2.9.9 à 2.10.13
* `Dépendance` Mise à niveau de JUnit version 4.12 -> 4.13.2
* `Dépendance` Mise à jour du plugin Gradle Kotlin de 1.3.10 à 1.4.10 puis 1.6.0
* `Dépendance` Mise à jour de Kotlinx Coroutines de 1.0.1 à 1.5.2-native-mt
* `Dépendance` Mise à jour de LeakCanary de 1.6.1 à 2.7
* `Dépendance` Mise à niveau de LicensesDialog de 1.8.1 à 2.2.0
* `Dépendance` Mise à jour de Material Dialogs de 0.9.2.3 à 0.9.6.0
* `Dépendance` Mise à jour d'OkHttp3 de 3.10.0 à 5.0.0-alpha.2 puis 5.0.0-alpha.3
* `Dépendance` Mise à niveau de ReactiveX RxJava2 RxAndroid version 2.0.1 -> 2.1.1
* `Dépendance` Mise à niveau de ReactiveX RxJava2 version 2.1.2 -> 2.2.21
* `Dépendance` Mise à jour de Retrofit2 Converter Gson de 2.3.0 à 2.9.0
* `Dépendance` Mise à jour de Retrofit2 Retrofit de 2.3.0 à 2.9.0
* `Dépendance` Mise à jour de Zip4j de 1.3.2 à 2.9.1
* `Dépendance` Mise à niveau de la version du moteur Rhino de 1.7.7.2 à 1.7.13 puis 1.7.14-SNAPSHOT
* `Dépendance` Mise à niveau d'OpenCV de 3.4.3 à 4.5.4