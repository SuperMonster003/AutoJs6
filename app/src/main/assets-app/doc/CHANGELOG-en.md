******

### Release History

******

# v6.8.1

###### 2026/12/05 - Final version; the project is no longer maintained

* `Hint` AutoJs6 announced its permanent end of maintenance on 2026/12/2, and 6.8.1 is the final version; the source code, documentation and past discussions remain on GitHub, and the repositories will be archived as read-only in 2026/12
* `Hint` The domain autojs6.com no longer belongs to this project after it expires on 2027/3/23, and the online documentation and short links in older versions stop working then; please rely on the addresses on GitHub, and the documentation now lives at https://supermonster003.github.io/AutoJs6-Documentation/
* `Hint` The Pinyin4j plugin 1.4.0 and the Java Libraries plugin 1.0.0 require AutoJs6 6.8.1; after upgrading, scripts can use their Java classes directly again (such as net.sourceforge.pinyin4j.PinyinHelper, org.apache.commons.lang3.StringUtils), written as before 6.8.0, and packaged apps can include these classes too
* `Hint` Packaged apps no longer contain the features used only by AutoJs6; modules that need plugins, such as camera, gallery and terminal, are unavailable in packaged apps and report PACKAGED_APP_UNAVAILABLE when called
* `Feature` "Plugin Required" dialog, for listing the missing plugins when a script fails because plugins are missing; tapping "Install" opens the plugin installation wizard with these plugins selected (when running in the background, a notification is sent instead and an install link is given in the log)
* `Feature` The plugin lists of the Plugin Center and the home Plugins tab support filtering by category: the chip row above the list shows each category with its number of plugins, and works together with search, filter and sort (AutoJs4 Runtime moves to "Script runtimes", and Bundled Libraries and Java Libraries to the new "Script libraries")
* `Feature` The plugin lists of the Plugin Center, the home Plugins tab and the plugin installation wizard support several columns, and the Plugin Center and the Plugins tab also support split panes, each with its own category, filter, sort and search (columns follow the list width by default, or can be set separately for portrait and landscape; in narrow columns the buttons move into the "More" menu and the state is shown by the color of the name and an icon) (entry: Plugin Center menu > Multi-column)
* `Feature` Plugin Center can update all updatable plugins at once: the number of updatable plugins and their total size are shown above the list, tapping "Update all" opens a checklist, and after confirming, the ticked plugins are downloaded and installed one after another (the update can be stopped midway, and packages already downloaded are kept; plugins that are switched off stay off after the update)
* `Feature` The plugin lists of the Plugin Center and the home Plugins tab support multi-select by long press, for enabling, disabling, updating, installing, uninstalling and hiding the selected plugins in batch, and for showing or hiding their launcher icons (each action applies only to the plugins it fits, and afterwards a message tells how many were processed and skipped)
* `Feature` "Prefetch update packages" switch and "Package cache" option on the global settings page of Plugin Center: the former downloads new plugin versions in advance with the daily update check on an unmetered network, and the latter is for viewing and clearing downloaded installation packages (prefetching requires "Auto check plugin updates" to be on) (entry: Plugin Center menu > Global settings)
* `Feature` "Open plugin settings", "Release history" and "About plugin and developer" on the plugin settings page of Plugin Center, for opening the plugin's own settings page (such as the port and token of MCP Server), viewing what changed in each version, and viewing the developer information and opening the project page, respectively; third-party plugins can declare their settings page in the manifest (see Project documentation > [Plugin settings page entry](https://supermonster003.github.io/AutoJs6-Documentation/#/plugins?id=%e6%8f%92%e4%bb%b6%e8%ae%be%e7%bd%ae%e9%a1%b5%e5%85%a5%e5%8f%a3))
* `Feature` "Choose ABI to download and install" option in the menu of the plugin details dialog, for choosing by hand which ABI version of a plugin to download (items that do not apply are grayed out with the reason); the chosen ABI is remembered per plugin and reused by later updates, and can be set back to "Automatic" (entry: Plugin Center > plugin details > menu > Choose ABI to download and install)
* `Feature` Scripts can use the Java classes exported by official plugins directly again, written as before 6.8.0 (currently Pinyin4j from the Pinyin4j plugin 1.4.0 or later, and Apache Commons Lang3, Commons IO and Jackson from the Java Libraries plugin 1.0.0 or later); when the plugin is not installed or not enabled, or a Java library no longer built in since 6.8.0 is used, the error message is followed by install guidance or a replacement module
* `Feature` Packaged apps can include the Java packages of official plugins used by scripts (currently the Pinyin4j and Java Libraries plugins), so devices running the packaged app no longer need these plugins installed (the plugins must be installed and enabled on the packaging device; if the packages cannot be included, the dialog shown after a successful build explains why)
* `Feature` alarms module, for creating, modifying, deleting and querying alarms, controlling ringing alarms, using timers and a stopwatch, and binding scripts to alarms or listening for alarm events in scripts (requires the 3-Chime Alarm plugin; timers and the stopwatch require 1.1.0 or later)
* `Feature` Holidays and dismiss challenges for the alarms module: alarms.holidays looks up holidays and makeup workdays, and alarms can skip holidays or ring only on workdays; a new alarm can require solving math problems, shaking the phone or typing text before it can be dismissed (holidays require 3-Chime Alarm 1.2.0 or later, and dismiss challenges require 1.3.0 or later)
* `Feature` alarms.system, for setting alarms and timers through the system clock app, opening the alarm or timer list, dismissing or snoozing a ringing alarm, and querying the next alarm in the system (no plugin required; the actual result depends on the system clock app)
* `Feature` camera module, for listing cameras, previewing in ui layouts or floating windows, analyzing frames one by one (frames can be passed directly to modules such as ocr and barcode for recognition), taking photos, and controlling flash, zoom, exposure and focus (requires the 3-Prism Camera plugin) (see Sample code > 3-Prism Camera)
* `Feature` video and audio modules (also available as $video / $audio), for processing video and audio, such as trimming, concatenation, speed changes, transcoding, capturing frames, making GIFs, subtitles and mixing, also usable in Node.js and Bun scripts (requires the 3-Slate Studio plugin; Bun scripts need "Bun video and audio" turned on in the Bun Runtime plugin settings) (see Sample code > 3-Slate Studio)
* `Feature` video.record and audio.record, for recording the screen (optionally together with the microphone or the sound played by the device) and recording audio; the file is saved to the target path only after recording stops, and no file is left behind when recording is cancelled or fails, which also applies to the recorder module of Node.js and Bun scripts (no plugin required; call images.requestScreenCapture before recording the screen)
* `Feature` xlsx module (also available as $xlsx), for reading, writing, converting, merging, splitting and encrypting xlsx/xlsm/xls/csv/tsv/ods spreadsheet files, editing worksheets cell by cell, producing reports by filling data into templates, adding charts, rendering spreadsheets as images and showing spreadsheets in a viewer (requires the 3-Tally Sheet plugin; templates, charts, images and ods require 1.1.0 or later) (see Sample code > 3-Tally Sheet)
* `Feature` pdf module (also available as $pdf), for reading the information, text and outline of PDFs, rendering pages as images, merging, splitting and reordering pages, creating PDFs from images, text or HTML, encrypting, filling in forms, adding watermarks and page numbers, compressing, changing document properties, and turning scanned documents into searchable PDFs (requires the 3-Paper PDF plugin; forms, watermarks, compression and searchable PDFs require 1.1.0 or later, and searchable PDFs also require any OCR plugin) (see Sample code > 3-Paper PDF)
* `Feature` Packaged apps support the xlsx and pdf modules, requiring the 3-Tally Sheet or 3-Paper PDF plugin at runtime (the required permissions are added automatically when packaging; Node.js projects need to declare the files capability, and Bun projects need to declare xlsx.control or pdf.control in hostCapabilities)
* `Feature` The "Build APK" page adds "Languages to keep" and "System services" options, for keeping only some of the interface languages to make the app smaller, and for leaving out the accessibility service or the notification listener service so that the packaged app does not appear in the matching system lists (requires the APK Builder Template plugin 1.3.0 or later)
* `Feature` The menu of the project config page adds "Use canonical keys", which renames the alias keys in project.json (such as package, version_code, splashText) to their canonical keys at once, with all settings unchanged (see Project documentation > [Use canonical keys](https://supermonster003.github.io/AutoJs6-Documentation/#/projectConfig?id=%e6%94%b9%e7%94%a8%e8%a7%84%e8%8c%83%e9%94%ae%e5%90%8d)) _[`issue #598`](https://github.com/SuperMonster003/AutoJs6/issues/598)_
* `Feature` Official plugins can open the code they generate in the AutoJs6 editor as a new unsaved script, which is saved after the user confirms
* `Feature` Export, import and periodic backups on the "Manage AutoJs6 settings" page support the settings of official plugins: plugins containing keys or tokens are unchecked by default and saved encrypted, and settings.categories and settings.export can also list and export plugin settings (requires plugin support, starting with 3-Macaw Speech 1.5.0, MCP Server 1.3.0 and 3-Stove Agent 1.4.0 or later) (see Project documentation > [Settings](https://supermonster003.github.io/AutoJs6-Documentation/#/settings))
* `Feature` Companion packs (.aj6pack files), for putting official plugins, settings, the permission profile and the scripts in the working directory into one file, so that a device with a freshly installed AutoJs6 gets its plugins installed, settings imported, permissions requested and files written in one go (credentials are encrypted, and the pack is checked and confirmed before it is applied) (entry: Settings > Manage AutoJs6 settings > Export companion pack / Apply companion pack) (see Project documentation > [Companion Pack](https://supermonster003.github.io/AutoJs6-Documentation/#/companionPack))
* `Feature` Companion packs can be deployed from a computer over adb to one or more devices: with the command line tool autojs6-companion (npm package) on the computer, one command installs AutoJs6 and the plugins, grants permissions, imports settings and writes files, usually with no tap on the device (requires USB debugging) (see Project documentation > [Companion Pack](https://supermonster003.github.io/AutoJs6-Documentation/#/companionPack?id=从电脑部署))
* `Feature` "Clear plugin center cache" option on the Developer options page, for clearing the online index, installed plugin information, downloaded installation packages and icon cache (entry: Settings > Developer > Developer options > Cache and reset)
* `Feature` "Screen capture scope" option on the Settings page, for choosing a single app or the entire screen in the screen capture permission dialog on Android 14 and later (the entire screen by default; when only a single app is captured, capture coordinates may differ from screen coordinates) (entry: Settings > Script running) _[`issue #591`](https://github.com/SuperMonster003/AutoJs6/issues/591)_
* `Feature` The notification of "Screen capturer foreground service" names the current capturers (script file name, web page title, MCP client name or plugin name) and gains a "Stop" button for ending all screen capture sessions (for systems that offer no way to stop screen capture, such as HyperOS) _[`issue #601`](https://github.com/SuperMonster003/AutoJs6/issues/601)_
* `Feature` "Restart when not responding" option on the Settings page, for restarting AutoJs6 automatically when its main thread stays unresponsive for the selected time (for example, a script looping forever on the UI thread), and "Hang reports" in the developer options, for viewing the reports written (60 seconds by default; at most 2 automatic restarts within 10 minutes) (entry: Settings > Script running)
* `Feature` Debugging of AutoJs6 scripts (TypeScript included) and Node.js scripts with VS Code and other debuggers that support the Debug Adapter Protocol (DAP) through the 3-Probe Debugger plugin, with breakpoints, logpoints, data breakpoints, stepping, the call stack and variable viewing; scripts can use the debugging module to tell whether they are being debugged (data breakpoints require the plugin 1.1.0 or later; debugging in VS Code requires the VSCode plugin 1.3.0 or later; debugging Node.js scripts also requires the Node.js Runtime plugin 2.2.0 or later) (see Sample code > 3-Probe Debugger) _[`issue #62`](https://github.com/SuperMonster003/AutoJs6/issues/62)_
* `Feature` "Debug service" switch in the home drawer, for starting the debug service of the 3-Probe Debugger plugin for debuggers to connect to, and "Debug run" in the file manager and the editor, for letting a script wait for a debugger to connect before it runs (requires the 3-Probe Debugger plugin)
* `Feature` A debug panel at the bottom of the code editor while debugging, with four pages: "Variables", "Watch", "Call Stack" and "Breakpoints", supporting conditional breakpoints, logpoints and data breakpoints (pausing when a value changes); breakpoints and watch expressions are saved with the file, and breakpoints in child threads and timer callbacks also stop (with the Ace engine, setting breakpoints by long-pressing a line number requires the Ace Editor plugin 2.51.0 or later)
* `Feature` The speech module supports loading the speech engines in advance and keeping them loaded (speech.prepare and the keepLoaded option), background wake sessions, and reading and writing the resident wake word (speech.resident), which can also be set to run a script; recognition results can also carry a timestamp for each word, for making subtitles (requires 3-Macaw Speech 1.6.0 or later, and timestamps require 1.7.0 or later) (see Project documentation > [Speech](https://supermonster003.github.io/AutoJs6-Documentation/#/speech))
* `Feature` The speech.wake method supports the autoYield option, for yielding the microphone while another app (such as a recorder or the voice input of a keyboard) records and resuming after it stops; pause/resume methods of wake sessions and pause/resume methods and paused property of the speech.resident object, for pausing wake word detection and releasing the microphone; the speech.resident.set method supports autoYield, for setting whether the resident wake word yields the microphone while another app records; when another app is recording and the plugin cannot open the microphone or only receives silence, the error code is MICROPHONE_BUSY (requires 3-Macaw Speech 1.7.0 or later) (see Project documentation > [Speech](https://supermonster003.github.io/AutoJs6-Documentation/#/speech))
* `Feature` File manager favorites and recent items, for keeping frequently used directories and files and listing recently opened files and directories; entries can be dragged to reorder, pinned and removed, and tapping an entry can be set to open it directly or to go to the file location (recent directories need "Record folders" turned on) (entry: path menu > Favorites / Recent, Settings > File explorer)
* `Feature` The file list of the file manager can show several columns, and the main file page can also be split into panes, each with its own directory and back / forward history, with files copied and moved straight between panes (columns follow the list width by default, and the numbers of columns and panes can also be set separately for portrait and landscape) (entry: path menu > Multi-column, Settings > File explorer > Multi-column)
* `Feature` The lists of the main file page of the file manager, Plugin Center and the home Plugins tab support pinching: pinching in adds a column and spreading the fingers removes one (with split panes, it adds or removes a pane), and while pinching, a floating bar at the bottom switches the display mode and adjusts the number
* `Feature` File manager "Customize menu items" page, for adjusting the order, visibility and grouping of the items in the file and folder menus (long-press and drag to reorder; the default can be restored in one tap) (entry: file / folder menu > More > Customize menu items, Settings > File explorer > Customize menu items)
* `Feature` A top-level menu for each plugin in the file and folder menus, holding the actions of the plugin (such as the "AutoJs4" menu, shown only while the AutoJs4 Runtime plugin is installed); "Version history", "Send" and "Open by other apps" moved into "More", and the "Install AutoJs4 Runtime" item is removed (the plugin can be installed from the Plugin Center)
* `Feature` File manager supports opening xlsx/xlsm/xls/csv/tsv/ods spreadsheet files through the 3-Tally Sheet plugin and using the spreadsheet tools on ods files (without the plugin, a prompt offers to install it from the Plugin Center; ods requires the 3-Tally Sheet plugin 1.1.0 or later)
* `Feature` File manager supports opening PDF files through the 3-Paper PDF plugin, and "Make searchable PDF" in the menu of a PDF file runs text recognition on a scanned PDF and creates a searchable copy in the same folder (without the plugin, a prompt offers to install it from the Plugin Center; making searchable PDFs requires the 3-Paper PDF plugin 1.1.0 or later and any OCR plugin)
* `Fix` Issue where input fields in some dialogs kept their underline in the theme color while showing an error message, unlike their labels, which had turned to the error color
* `Fix` Issue where "Shortcut backup" took the place of "Plugins" in the app icon's shortcut menu; restored the Plugin Center entry with consistent icon and label styling
* `Fix` Issue where unavailable items in toolbar menus had the same color as available ones in the light theme, making them hard to tell apart
* `Fix` Issue where, with night mode set to "Follow system", some icons and colors in Plugin Center and other screens kept the previous theme when AutoJs6 was opened after the system light or dark theme had been switched while it was not running
* `Fix` Issue where category titles on the settings page and similar pages were aligned to the left in right-to-left layouts when showing left-to-right text, opposite to the alignment of the settings items
* `Fix` Issue where launching a script through an Intent with a local path without the file:// prefix showed "Cannot process file", and options of app.startActivity / app.intent given as strings concatenated at runtime were ignored, so the target app could not be taken to the specified page _[`issue #587`](https://github.com/SuperMonster003/AutoJs6/issues/587)_
* `Fix` Issue where key, touch, notification and other event listeners of the events module ran on the UI thread, so that calling click in them made the app unresponsive and calling methods such as findOne threw errors _[`issue #590`](https://github.com/SuperMonster003/AutoJs6/issues/590)_
* `Fix` Issue where AutoJs6 crashed, turning off the accessibility service as well, when a JS function passed as a Java interface (such as the listener of view.setOnClickListener) threw an exception on the UI thread (now only the failing script ends)
* `Fix` Issue where currentPackage / currentActivity / currentComponent still returned the previous app for a while after returning to the launcher or back to an app from the recents, and threw an exception that stopped the script after the Shizuku user service ended unexpectedly (see Project documentation > [Foreground app](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=%e5%89%8d%e5%8f%b0%e5%ba%94%e7%94%a8%e7%9a%84%e5%88%a4%e5%ae%9a-foreground-app)) _[`issue #585`](https://github.com/SuperMonster003/AutoJs6/issues/585)_
* `Fix` Issue where setTimeout / setInterval timers never ran while a listener was slow (such as the output event listener of a shell.spawn process that keeps printing)
* `Fix` Issue where several scripts or engines capturing the screen at the same time interrupted each other, so that captures failed and the permission dialog kept popping up; captureScreen waited a long time and then returned a stale frame after another screen mirroring or recording started; and asynchronous screen capture occasionally crashed _[`issue #551`](https://github.com/SuperMonster003/AutoJs6/issues/551)_
* `Fix` Issue where hasService of shizuku.state could stay false while Shizuku was running and had granted access, and shizuku commands run before Shizuku connected wrongly reported "No permission to access Shizuku" (they now wait for the connection first, and report "Shizuku is not running or not connected yet" if it still does not connect)
* `Fix` Issue where, after "Usage stats access" was granted with an adb command, the home drawer and the Permission wizard still showed it as not granted, and auto.setFlags with useUsageStats still reported the permission as missing
* `Fix` Issue where the http module kept its previous way of connecting after the system proxy was turned on, turned off or changed, and client.proxy set to null did not follow the system proxy
* `Fix` Issue where the Rhino engine could throw an exception when reading the call stack of an Error object (such as new Error().stack) in an async function
* `Fix` Issue where source files saved in the editor while a Node.js project was running were restored to their content from the start of the run once it ended
* `Fix` Issue where scrolling the list or switching home tabs with a swipe starting on a plugin icon in Plugin Center triggered a long press by mistake; options of the home floating button menu could not be tapped when it was expanded again while collapsing; switching to the Plugins tab right after the home page opened could cause a crash; the "Plugin center" icon in the floating button menu was too small; and long-pressing the floating button on other tabs after the page was recreated still opened Plugin Center
* `Fix` Issue where the empty-state hint of Plugin Center and the home Plugins tab sometimes still covered the plugin list after it had finished loading
* `Fix` Issue where the home page kept redrawing while the welcome prompt was shown, increasing battery drain
* `Fix` Issue where the enabled state of a plugin newly installed or just switched on in Plugin Center was not saved when AutoJs6 was ended right afterwards, and an enabled plugin was switched off permanently when its signature could not be read for a moment (such as during a reinstall)
* `Fix` Issue where, after Plugin Center briefly failed to connect to a plugin, script calls to that plugin kept reporting "is not enabled in Plugin Center" or wrongly reported "Missing plugin" (the plugin is now reconnected first, and if it still cannot be connected, the list shows "Switched off for now" with the reason for it, distinct from switching it off by hand)
* `Fix` Issue where Plugin Center offered plugin updates that need a higher version of AutoJs6, leaving the plugin impossible to enable after the update (such updates are now not offered until AutoJs6 meets the requirement, and the required version is stated before installing)
* `Fix` Issue where, on x86_64 emulators with ARM translation (such as MuMu Player), plugins such as OpenCV, ImageQuant and 3-Block Compose chose native libraries by the ABI of the device instead of that of the AutoJs6 process and failed to load (ordinary phones are not affected)
* `Fix` Plugin install wizard recorded a plugin as cancelled although it had been installed when "Stop installing" was tapped just as its installation was finishing
* `Fix` Issue where, when another app on the device was registered as an APK installer (such as MT Manager), an app chooser popped up before every plugin or APK installation (APKs now go straight to the system's own installer)
* `Fix` Issue where plugin update details were not shown in the app language, and release history was empty or missed versions
* `Fix` Issue where turning the MCP Server switch on again always failed after it was turned off before startup finished, and the switch was turned off after the system force-stopped the MCP Server plugin (the plugin is now woken and reconnected automatically, and when it cannot be recovered for now, the reason and suggested settings are shown)
* `Fix` Issue where opening the MCP Server settings from the home drawer opened the plugin settings page of Plugin Center instead of the plugin's own settings page when the MCP Server switch had never been toggled in Plugin Center _[`MCP Server #3`](https://github.com/SuperMonster003/AutoJs6-Plugin-MCP-Server/issues/3)_
* `Fix` Issue where, when the system blocked the connection between AutoJs6 and official plugins (such as the association start and background restrictions of vivo / ColorOS / Flyme and similar systems), the MCP Server switch and Plugin Center only gave vague or English messages, and "Activate" had to be tapped twice (they now show "Connection blocked by the system" and the items to allow in the system settings, and can open the matching settings page directly) _[`MCP Server #3`](https://github.com/SuperMonster003/AutoJs6-Plugin-MCP-Server/issues/3)_
* `Fix` Issue where, when an accessibility companion plugin (such as 3-Adapt A11y) was set to follow AutoJs6, its accessibility service was turned off after the system force-stopped the plugin and had to be turned on again by hand (AutoJs6 now turns it back on with its own Root, "Write secure settings" or Shizuku permission)
* `Fix` Issue where the connection between AutoJs6 and a plugin was never released after 3-Stove Agent disconnected before the connection completed, browsing an archive returned early, packaging was aborted, or an operation calling a plugin was cancelled just as it connected
* `Fix` Issue where, when the script directories set in the 3-Stove Agent plugin did not meet the requirements, the first connection only reported a timeout without giving the reason, and scripts calling an AI plugin and 3-Stove Agent tasks waited out the whole request timeout before failing when the plugin could not be connected (the reason is now given at once, and ai.agent.status also explains why the connection failed) _[`issue #589`](https://github.com/SuperMonster003/AutoJs6/issues/589)_
* `Fix` Issue where the packaging dialog stayed stuck without any notice after the system paused the APK Builder plugin process during app packaging, and cancelling during the signing step was treated as a failed packaging (requires the APK Builder Template plugin 1.3.0 or later)
* `Fix` Issue where, when the code editor used the Ace engine, a slow engine response caused the text from before the changes to be saved or run, and after the Ace Editor plugin was updated while AutoJs6 was running, the engine was loaded twice and the screen flashed white every time a file was opened
* `Fix` Issue where, on Android 7.x, tapping the text area did not bring up the soft keyboard when the code editor used the JsDroidEditor engine, and saving scripts failed with fchmod EPERM and Save As to external storage did not work
* `Fix` Issue where the app crashed after switching to the background or opening another page such as the log page while the code editor had large unsaved changes
* `Fix` Issue where "Beautify code" always reported a failure when the code editor used the JsDroidEditor engine, and formatting split numeric separators, BigInt literals and private class members, causing syntax errors (when formatting fails, the reason is now given and the code stays as it was)
* `Fix` Issue where "Copy" on the log page stalled the interface when there were many logs, and copied nothing on some devices (it now copies the latest part that the clipboard can hold and shows the number of entries, and the logs can also be shared or exported as a file instead)
* `Fix` Issue where turning on server mode on Android 17 and later turned the switch off again immediately, server mode could not be turned on when local network discovery failed to start, and the address shown did not update after a network switch (an explanation now appears when the "Local network" permission is missing, and the reason is given when server mode cannot be turned on) _[`issue #600`](https://github.com/SuperMonster003/AutoJs6/issues/600)_
* `Fix` Issue where transferring large data with the VSCode or JetBrains plugin led to the other side being wrongly taken for unresponsive and disconnected, projects without packageName and similar fields could not run through the VSCode plugin, and the runtime could not be reclaimed after a run ended (the reason why extracting a project failed is now shown in the VSCode output) _[`issue #597`](https://github.com/SuperMonster003/AutoJs6/issues/597)_
* `Fix` Issue where some texts in the multilingual interface were mistranslated or missing translations
* `Fix` Issue where opening documentation pages other than the home page showed 404 when the documentation source was set to "Online docs"
* `Fix` Issue where, on Android 7.0, online documentation did not load, and scripts failed certificate validation when accessing HTTPS addresses of github.io and autojs6.com
* `Fix` Issue where launch options written as hideLogs, hideSplash and the like in project.json took the opposite effect in packaged apps, and their values flipped each time the project config was saved; values already flipped are not changed back automatically, so please check them once or use logsVisible and the like instead _[`issue #596`](https://github.com/SuperMonster003/AutoJs6/issues/596)_
* `Fix` Issue where, when project.json had format errors that could not be repaired automatically, options written with some key names, single quotes, escapes, unquoted values, comments or extra commas were ignored and took their default values, and keys of the same names in node, bun or agent were read as the project config (see Project documentation > [Key names and reading rules](https://supermonster003.github.io/AutoJs6-Documentation/#/projectConfig?id=%e9%94%ae%e5%90%8d%e4%b8%8e%e8%af%bb%e5%8f%96%e8%a7%84%e5%88%99))
* `Fix` After saving on the project config page, the project folder showed as a file of unknown type (a question mark icon with a size, and no "Run" and "Edit" buttons) when the file manager went back to the folder above the project
* `Fix` Issue where plugin actions in the file manager menus kept their names in the previous language after the interface language was switched, and tapping these actions while the plugin list was refreshing did nothing
* `Fix` "Copy to" in the file manager copying a directory into itself or one of its subdirectories again and again without end (a prompt now says this cannot be done, for moving too)
* `Fix` Issue where prompts popping up from the bottom during multi-select in the file manager and Plugin Center covered the multi-select toolbar, so that its buttons could not be tapped
* `Fix` Issue where the scroll position of the file manager list shifted after going back to a previous directory, entering or leaving split screen, or recreating the page, and collapsed categories expanded again
* `Fix` Issue where, after choosing Shizuku in the file manager, the code editor and other places, denying it in the permission dialog gave no explanation, and choosing it again after denying it and choosing not to be asked again did nothing at all
* `Fix` The page of the file manager only suggesting Shizuku or Root, without the reason of the failure, when reading a restricted directory such as Android/data with Shizuku or Root failed
* `Fix` Cursor and selection handles of input fields opened later (such as those of script interfaces) taking the theme color once it had been applied to those of another input field (Android 10 and above)
* `Fix` Issue where, when the project.json of a packaged app did not include the permissions needed for the foreground service, screen capture or running on boot, the app crashed as soon as "Foreground service" was turned on, failed only after the screen capture permission was granted, or did not run on boot without any hint (these permissions are now always kept when packaging, and the reason is stated directly when they are missing; apps already packaged need to be packaged again with the APK Builder Template plugin 1.3.0 or later) _[`issue #594`](https://github.com/SuperMonster003/AutoJs6/issues/594)_
* `Fix` Issue where packaged apps could not see other apps on Android 11 and later, so app.launch / launchApp returned false for installed apps, and app.launchApp did not launch the app with a launch entry when several apps shared the same name (apps already packaged need to be packaged again with the APK Builder Template plugin 1.3.0 or later) (see Project documentation > [app.launchApp](https://supermonster003.github.io/AutoJs6-Documentation/#/app?id=app-launchapp-appname))
* `Fix` Issue where packaged apps whose accessibility service was off asked to choose AutoJs6 instead of the packaged app itself, did not read useFeatures so continuation could not be used, and crashed as soon as the storage access dialog appeared with "Startup requires shared storage access" turned on (apps already packaged need to be packaged again with the APK Builder Template plugin 1.3.0 or later) (see Project documentation > [auto.waitFor](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=auto-waitfor))
* `Improvement` Considerably sped up the first access to Java packages and classes after dex / jar / aar files are loaded at runtime, and the first creation of objects of Java classes generated at runtime, such as JavaAdapter
* `Improvement` Screen capture sessions are now shared within the AutoJs6 process: the screen captures of scripts, child scripts, Node.js and Bun scripts, web pages, MCP Server and others share one permission grant and no longer interrupt each other, and images.getScreenCaptureOptions tells whether the session is shared and how many participants it has (can be turned off in the settings) (entry: Settings > Script running > Screen capture session sharing)
* `Improvement` Only one screen recording is now allowed at a time while several scripts share a screen capture session: another script starting a recording gets an error naming the one that is recording, and during the recording, captureScreen of the other scripts returns the frame being recorded
* `Improvement` Sped up images.captureScreen: on a still screen it returns the latest frame almost at once, several scripts capturing at the same time no longer queue, and when no new frame is available (such as with the screen off) it returns the previous screenshot sooner; the same applies to captures of Node.js and Bun scripts
* `Improvement` images.captureScreen now throws an exception that states the reason instead of showing the permission dialog again and again within the same run after its automatic screen capture request is denied or times out (an explicit call to images.requestScreenCapture requests it again) _[`issue #601`](https://github.com/SuperMonster003/AutoJs6/issues/601)_
* `Improvement` Changed the lookup of modules required by relative paths in the main script of a project when the main script is not in the project root: they are looked up in the project root first, then in the directory of the main script if not found there
* `Improvement` app.launch / launchPackage / launchApp now print a warning to the console when launching fails or may be blocked by the system, giving the reason and what to do (such as a missing "Display over other apps" permission), with the return value unchanged (see Project documentation > [Launch failures](https://supermonster003.github.io/AutoJs6-Documentation/#/app?id=%e5%90%af%e5%8a%a8%e5%a4%b1%e8%b4%a5%e6%88%96%e7%95%8c%e9%9d%a2%e6%9c%aa%e6%89%93%e5%bc%80-launch-failures))
* `Improvement` client.proxy of the http module now accepts strings such as "host:port", "socks5://host:port" and "direct", the request options gain proxy, which applies to the current request only, and a wrong value reports an error that lists the accepted forms (see Project documentation > [HttpRequestBuilderOptions](https://supermonster003.github.io/AutoJs6-Documentation/#/httpRequestBuilderOptionsType?id=p-proxy))
* `Improvement` The targetBytes and quality options of gallery.convert can now be used for PNG output, producing a lossily compressed PNG (requires 3-Maple Image 3.5.0 or later)
* `Improvement` Improved the reliability of plugin downloads: when raw.githubusercontent.com cannot be reached, the plugin list is fetched from the jsDelivr mirror instead; interrupted downloads are retried automatically and resume where they stopped; and if they still fail, the failure details are shown, with options to copy the download link or to download with a browser or the system download manager
* `Improvement` Plugin Center now downloads the plugins being installed or updated in the background, with the progress shown in the list item, several plugins downloading at once and no interruption when leaving Plugin Center; the size, package name, version and signature of installation packages are checked before installing, and verified packages are kept, so installing again after a cancel or failure needs no new download
* `Improvement` Made Plugin Center list items more compact: each item has two fixed buttons on the right, the main action (the install button or the enable switch) and "More"; the plugin title shows states such as newly installed, enabling failed and disabled by its color; and tapping elsewhere on the item shows the details
* `Improvement` Legacy SDK plugins installed on the device but not included in the plugin index (such as plugins from the Auto.js Pro era) now show "[ Legacy SDK Plugin ]" in place of the description in Plugin Center instead of "[ Unknown Description ]"
* `Improvement` Adjusted the plugin settings page of Plugin Center: "Show launcher icon" cannot be turned on for plugins without a launcher entry, "Hide plugin" became the "Show plugin" switch, the groups are reordered, and "Advanced Protection" of 3-Adapt A11y is shown only on Android 17 and later
* `Improvement` Improved the plugin usage instruction and release history pages: the former can copy the content, the Markdown or selected code blocks separately, and the latter has the plugin name as its subtitle and shows the release history bundled in the plugin when offline
* `Improvement` When the TypeScript Engine plugin refuses to compile (such as with an outdated system WebView), the first line of the console and the toast now show the reason the plugin gives instead of always saying that the TypeScript compiler plugin is unavailable
* `Improvement` Improved the plugin installation wizard: the plugin description toggle is on by default and remembers the choice, other plugins can be ticked under any preset, and "Custom" is shown after manual changes
* `Improvement` The Plugin Center menu and the plugin installation wizard now have an "Upgrading from 6.7 to 6.8" option for opening the upgrade guide in the project documentation (features now provided by plugins and the corresponding plugins, what common errors mean, what to do when plugin installation fails, etc.)
* `Improvement` Downloads of code generation models and editor fonts are now retried automatically when interrupted and resume where they stopped, and the next download URL is used when one fails
* `Improvement` Buttons, check boxes, radio buttons, input fields and links in dialogs that have no color of their own now follow the theme color (always blue before) and are adjusted automatically to the dialog background to stay legible (dialogs that scripts create with the dialogs module are unchanged)
* `Improvement` Added a "Developer" category to the Settings page, showing the previously hidden "Developer options" entry; the developer options are regrouped, "AI service settings" and "Mail settings" are now set in the interfaces of the 3-Stone AI and 3-Stamp Mail plugins themselves, and "GitHub Token" is moved to Plugin center settings > Online plugin source
* `Improvement` Changed the "Feedback" button on the "About" page to "GitHub" (opens the project home page); the long-press description of the "About app and developer" setting drops the "Join group" button, and it and the long-press description of the "Documentation source" setting note that AutoJs6 is no longer maintained
* `Improvement` Completed the "Licenses" list on the "About" page with the open source libraries AutoJs6 actually uses and their licenses (21 items before, 43 added)
* `Improvement` Restricted accessibility settings can now be cleared automatically through Shizuku or Root, the accessibility service manager highlights them only when the restriction is confirmed, and manual steps are given when they cannot be cleared
* `Improvement` auto(mode) (such as auto("fast")) now makes sure the accessibility service is enabled like auto(): when the service is off and cannot be enabled automatically, it opens the accessibility settings and stops the script (see Project documentation > [auto](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=auto-mode))
* `Improvement` Logs on the log page can now still be viewed after the app restarts or is ended by the system, the page keeps its scroll position and text size after being recreated, and a long press on a log entry starts multi-select for copying or sharing
* `Improvement` The log warning that the runtime "was not reclaimed" now gives the location of the memory diagnostics page, which opens with a tap
* `Improvement` Client mode and server mode now recognize the AutoJs6 JetBrains plugin (for IntelliJ IDEA, WebStorm and others): the prompts and managers show the IDE name and version, and the start and end of scripts are reported to the IDE, so that the IDE's stop button can stop the script
* `Improvement` App packaging now shows an explanation dialog, from which the access can be granted directly, when the project or output location is on shared storage and AutoJs6 does not have "All files access"
* `Improvement` The packaging failure dialog now explains why when only "V1" is chosen as the signature scheme on the "Build APK" page (apps signed with V1 only cannot be installed on Android 11 and later), and suggests choosing a scheme that includes V2
* `Improvement` Packaged apps no longer declare the pages and entries of AutoJs6 itself (home page, settings, editor, Plugin Center, home screen widgets, Tasker plugin and so on), app.startActivity and similar methods can only open the packaged app's own settings page and log page, and layout analysis no longer offers "Generate code"
* `Improvement` Packaged apps no longer include the DEX compiler, and jar and aar files in the project are converted to DEX in advance when packaging; jars obtained only at runtime need the "Runtime DEX compilation" option checked on the "Build APK" page
* `Improvement` Packaged apps no longer contain the interface, companion pack, file manager, Plugin Center, packaging and compilation code used only by AutoJs6 or the related libraries, nor the client code of the Python, Lua, QuickJS, AutoJs4, Java and Kotlin Runtime plugins, which, together with dropping the built-in DEX compiler, makes them about 17 MB smaller in total; when scripts use these features or libraries, the error says that they are only available in AutoJs6 (see Project documentation > [AutoJs6 pages and classes missing from packaged apps](https://supermonster003.github.io/AutoJs6-Documentation/#/qa?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%ad%e6%b2%a1%e6%9c%89%e7%9a%84-autojs6-%e9%a1%b5%e9%9d%a2%e4%b8%8e%e7%b1%bb)) (see Project documentation > [Libraries not included in packaged apps](https://supermonster003.github.io/AutoJs6-Documentation/#/scriptingJava?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%8d%e5%8c%85%e5%90%ab%e7%9a%84%e5%ba%93))
* `Improvement` In packaged apps, camera, gallery, terminal, yolo, installer and plugins.tools, as well as the parts of alarms, video, audio, files.batchRename and ai.agent that need plugins, are now unavailable: status queries report them as unavailable, and other calls throw an error with the code PACKAGED_APP_UNAVAILABLE (alarms.system, video.record and audio.record work as usual) (see Project documentation > [AutoJs6 pages and classes missing from packaged apps](https://supermonster003.github.io/AutoJs6-Documentation/#/qa?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%ad%e6%b2%a1%e6%9c%89%e7%9a%84-autojs6-%e9%a1%b5%e9%9d%a2%e4%b8%8e%e7%b1%bb))
* `Improvement` Removed the "Stable mode" checkbox, which had no effect, from the project config page, and the project.json of the 3 projects under "Layout" in the sample code now uses canonical keys (by [X-SCI-TECH](https://github.com/X-SCI-TECH)) _[`issue #598`](https://github.com/SuperMonster003/AutoJs6/issues/598)_ _[`pr #599`](https://github.com/SuperMonster003/AutoJs6/pull/599)_
* `Improvement` Added more directly editable items to the project config page (project type, launch config, splash slug text and "APK build options", collapsed by default) and "Edit project.json" to its menu, and the page reads the file again on returning from the editor
* `Improvement` The project config page and the build page now keep the keys they do not cover and their original positions when saving project.json, and arm64 in abis is recognized as arm64-v8a
* `Improvement` The default script working directory is now created automatically once storage access is granted, instead of showing "Directory does not exist"; without the access, the file manager explains the required permission and offers a "Grant permission" button
* `Improvement` Changed the "Directory access" dialog of the file manager to a list of options with icons, each with a description of its purpose and its status, and unavailable options are grayed out with the reason
* `Improvement` Rearranged the path menu of the file manager: the buttons are in two rows with shorter labels, Android/data and the like moved into "More", which is collapsed by default, the menu stays open while a dialog or settings page opened from it is shown, and on wide screens it shows at the end of the path bar
* `Improvement` Long-pressing any segment of the path bar at the top of the file manager copies the full path from the root to that segment
* `Improvement` Renamed "Edit backups" of the file manager to "Privileged edit backups" with an explanation of its purpose (copies saved automatically before editing with Shizuku / Root), and the item is grayed out with the reason when no authorization has been granted
* `Improvement` Adjusted the row buttons of the file manager: tapping a package, an image or an audio / video file shows its information, viewing and playing use the row buttons, image rows gain "Edit", project folder rows gain "Run" and "Edit", and file rows no longer show plugin icons
* `Improvement` Improved the messages shown when a plugin action or an archive operation fails in the file manager: they now use the interface language and explain the cause and what to do, instead of an internal error message in English; when a folder in an archive cannot be read, the archive can be reopened directly
* `Dependency` Localized CircularReveal version 2.0.1
* `Dependency` Localized commonmark-java version 0.9.0
* `Dependency` Localized EasyWindow (for Toaster) version 10.3
* `Dependency` Localized Toaster version 12.6
* `Dependency` Added SLF4J API version 1.7.21

# v6.8.0

###### 2026/11/03 - Some features moved to plugins; upgrade with care

* `Hint` Some built-in features are now provided by independent plugins (such as OCR, barcode recognition, OpenCV, OpenCC, Pinyin, MediaInfo, the terminal and offline project documentation); install and enable the corresponding plugins in the Plugin Center before use
* `Hint` Promise and some syntax behaviors of the Rhino engine now follow the ECMAScript specification (for example, Promise callbacks run as microtasks and reassigning a const variable throws a TypeError); scripts relying on the old behavior may need adjustments
* `Hint` The console element and floating console now display logs from the current script; global logs are available through the globalconsole element or the log page
* `Hint` The target SDK of packaged apps changes from 29 to 37; shared storage and local network access require permissions according to system requirements
* `Hint` When packaged apps use images or other features that depend on OpenCV, select the OpenCV plugin when packaging
* `Feature` Setup wizard, for completing permission requests and plugin installation in sequence on first use, with an entry in the home page welcome prompt after first launch (entry: Settings > Configuration > Setup wizard)
* `Feature` Plugin installation wizard, for selecting official plugins by category and installing them in batches, with silent installation through the 3-Setup Installer plugin when Shizuku/Root/Dhizuku authorization is available (entry: Setup wizard/the floating button menu on the home Plugins tab/the Plugin Center's "+" menu)
* `Feature` Permission wizard, for selecting required permissions and requesting them in sequence, with built-in "Standard"/"Minimal"/"All" profiles and custom profiles (entry: Setup wizard/the "Permissions" group title button in the home drawer)
* `Feature` Rhino engine supports class syntax, including fields, static blocks, private members and inheritance from built-in types such as Error/Array/Map, as well as extending Java classes and interfaces (see Project documentation > [Class syntax](https://supermonster003.github.io/AutoJs6-Documentation/#/classSyntax))
* `Feature` Rhino engine supports async/await, including async functions, async arrow functions, async methods, async generators and for await (see Project documentation > [async/await and continuation](https://supermonster003.github.io/AutoJs6-Documentation/#/asyncAwait))
* `Feature` Node.js Runtime and Bun Runtime plugins, for running Node.js and Bun scripts and projects, with access to most AutoJs6 scripting capabilities such as automation, images, UI and files
* `Feature` Python Runtime, Lua Runtime and QuickJS Runtime plugins, for running Python, Lua and QuickJS (JavaScript) scripts
* `Feature` Java Runtime and Kotlin Runtime plugins, for compiling and running Java/Kotlin source code (Java requires Android 7+, Kotlin requires Android 8+)
* `Feature` TypeScript Engine plugin, for compiling and running TypeScript files and projects, with type checking and TSX layouts in UI mode; scheduled tasks, shortcuts and the log page can also run TypeScript
* `Feature` ai module, for calling local or online models through AI provider plugins (such as 3-Stone AI), with streaming output, persistent sessions and structured JSON results (see Sample code > ai)
* `Feature` ai.agent script API, for starting and controlling 3-Stove Agent tasks (including plan mode and background tasks); scripts can also be registered for the agent to call (requires the 3-Stove Agent plugin) (see Sample code > agent)
* `Feature` MCP Server plugin, for accessing AutoJs6 script, file and device operations through MCP clients (entry: home drawer/Plugin Center)
* `Feature` compose module, for building interfaces, floating windows and dialogs with Jetpack Compose; the code editor can open interfaces in the 3-Block Compose visual designer for editing (requires the 3-Block Compose plugin) (see Sample code > 3-Block Compose)
* `Feature` speech module, for offline speech recognition, wake word detection, speech synthesis, speaker recognition and audio analysis (requires the 3-Macaw Speech plugin) (see Sample code > 3-Macaw Speech)
* `Feature` 3-Shell Terminal plugin, for using a terminal in the app; scripts can manage terminal sessions through the terminal global object (entry: home drawer/project toolbar/file manager folder menu) (see Sample code > Terminal)
* `Feature` installer module, for installing, updating and uninstalling apps, with silent operations through Shizuku/Root/Dhizuku (requires the 3-Setup Installer plugin) (see Project documentation > [Installer](https://supermonster003.github.io/AutoJs6-Documentation/#/installer))
* `Feature` mail module, for sending, receiving and searching emails, downloading attachments and watching for new emails (requires the 3-Stamp Mail plugin) (see Project documentation > [Mail](https://supermonster003.github.io/AutoJs6-Documentation/#/mail))
* `Feature` epub module, for reading e-book contents and opening the reader (requires the 3-Folio EPUB plugin) (see Project documentation > [EPUB](https://supermonster003.github.io/AutoJs6-Documentation/#/epub))
* `Feature` gallery module, for picking, viewing, editing and converting images (requires the 3-Maple Image plugin) (see Project documentation > [Gallery](https://supermonster003.github.io/AutoJs6-Documentation/#/gallery))
* `Feature` imgui global object, for building floating windows and full-screen interfaces with Dear ImGui (requires the ImGui plugin)
* `Feature` yolo module, for object detection through the YOLO plugin (see Project documentation > [YOLO](https://supermonster003.github.io/AutoJs6-Documentation/#/yolo))
* `Feature` files.batchRename method, for batch renaming files by rules such as find and replace, regular expressions, counters and dates, with preview and undo (requires the Batch Rename plugin) (see Project documentation > [Files](https://supermonster003.github.io/AutoJs6-Documentation/#/files))
* `Feature` plugins.tools module, for listing and calling tools provided by plugins (requires a plugin that provides tools) (see Project documentation > [Plugins](https://supermonster003.github.io/AutoJs6-Documentation/#/plugins))
* `Feature` images.quantize/quantizeToFile methods and the quantization option of images.save and related methods, for compressing PNG images (requires the Image Quantization plugin)
* `Feature` flow module and waitAsync global method, for chaining waits and operations, with branches, loops, timeouts, retries and cancellation (see Project documentation > [Flow](https://supermonster003.github.io/AutoJs6-Documentation/#/flow))
* `Feature` Automation methods such as smartClick/scrollUntil/typeInto/launchAndWait and waiting methods such as waitForIdle/waitForToast, for clicking widgets, scrolling to find, entering text and switching apps (with Flow chaining support)
* `Feature` select method supports string selector syntax, combining attributes, regular expressions and boolean conditions
* `Feature` Methods such as isStale/waitUntilGone/toJSON/first/last/clickEach for UiObject and widget collections, for waiting on node states, serialization and per-widget operations
* `Feature` auto.findWindows/explain/dump methods, for getting windows by conditions, diagnosing selectors and dumping node trees
* `Feature` shell.spawn/shizuku.spawn methods, for running commands as processes and reading output in real time, with input writing, pseudo-terminals and process termination (the adb option and shizuku.spawn require Shizuku, the root option requires Root access)
* `Feature` Shell constructor supports the { cmd, root, adb, pty, env, cwd } options object, with new methods such as $shell.setDefaultOptions/checkAccess (compatible with Auto.js Pro)
* `Feature` settings module, for reading, modifying and exporting app settings by category (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (see Project documentation > [Settings](https://supermonster003.github.io/AutoJs6-Documentation/#/settings))
* `Feature` work_manager module, for managing scheduled tasks and broadcast tasks (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (see Project documentation > [Work Manager](https://supermonster003.github.io/AutoJs6-Documentation/#/workManager))
* `Feature` power_manager module, for querying and requesting battery optimization exemptions (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (see Project documentation > [Power Manager](https://supermonster003.github.io/AutoJs6-Documentation/#/powerManager))
* `Feature` memory module, for reading AutoJs6 memory diagnostics in scripts, such as memory snapshots, unreclaimed script runtimes and hprof heap dumps (see Project documentation > [Memory](https://supermonster003.github.io/AutoJs6-Documentation/#/memory)) _[`issue #452`](https://github.com/SuperMonster003/AutoJs6/issues/452)_
* `Feature` tts module, for text-to-speech (see Project documentation > [Text to Speech](https://supermonster003.github.io/AutoJs6-Documentation/#/tts))
* `Feature` pangu global object, for spacing and checking mixed CJK and Western text (see Project documentation > [Text Spacing](https://supermonster003.github.io/AutoJs6-Documentation/#/pangu))
* `Feature` Methods such as distance/blend/contrast/harmony and the colors.theme object for the colors module, for color calculations, palette generation, OKLab/OKLCH color space conversion and changing the app theme color (see Sample code > Images and colors)
* `Feature` images.countPointsByColor/getMeanColor methods, for counting pixels matching a color and getting the mean color
* `Feature` device.getMarketName method and device.pageSize property (getter), for getting the device marketing name and the system memory page size _[`issue #513`](https://github.com/SuperMonster003/AutoJs6/issues/513)_
* `Feature` console.setTimeVisible/setTimeFormat/setColorful/setAvoidStatusBar/setInputVisible methods and the corresponding console.build options
* `Feature` runtime.loadAar/loadJarWithR8 methods, for loading AAR files dynamically and loading JAR files through the R8 Compiler plugin (the latter is experimental)
* `Feature` UI layouts support resources such as strings, colors, styles and images from the project res directory, selecting qualifier directories by night mode, language, screen orientation and more (see Project documentation > [User Interface](https://supermonster003.github.io/AutoJs6-Documentation/#/ui))
* `Feature` Native Android XML layouts support more widget attributes, ConstraintLayout/CoordinatorLayout layouts and Material components (see Project documentation > [Android XML attributes](https://supermonster003.github.io/AutoJs6-Documentation/#/uiAndroidAttributes))
* `Feature` ui.useAndroidLayout method, for enabling native Android layout widget support
* `Feature` globalconsole element in UI mode, for displaying global logs; console elements support title, style and input bar settings
* `Feature` Event listeners in UI mode support suspending coroutines (such as dialogs.confirm(...).await()), requiring the continuation feature to be enabled in the script project (see Project documentation > [Continuation](https://supermonster003.github.io/AutoJs6-Documentation/#/continuation))
* `Feature` Database callbacks of the sqlite module support the onDowngrade method, for handling database version downgrades (see Project documentation > [SQLite](https://supermonster003.github.io/AutoJs6-Documentation/#/sqlite))
* `Feature` "Manage AutoJs6 settings" page, for exporting/importing app settings by category, restoring defaults and undoing the last operation, with encrypted credentials and automatic backups (entry: Settings > Configuration > Manage AutoJs6 settings)
* `Feature` Shortcut backup feature, for automatically archiving home screen shortcuts, with export/import and batch restore (entry: Settings > Configuration > Shortcut backup)
* `Feature` Accessibility service manager, supporting starting/stopping services, clearing caches, self-checks, event monitoring and copying diagnostic information (entry: Accessibility service item in the home drawer)
* `Feature` File manager supports selecting multiple files and batch copying/moving/deleting, with a new path bar for jumping to parent folders, going back/forward and switching to the SD card
* `Feature` File manager supports browsing restricted folders and editing their files through Shizuku or Root (requires the corresponding authorization; accessible locations depend on the system)
* `Feature` "Floating run" option in the file manager script menu, for running/stopping scripts, editing files and viewing logs through a floating toolbar
* `Feature` File manager supports browsing archives, previewing Markdown/HTML files, viewing images, playing audio/video and opening e-books through the corresponding plugins
* `Feature` File manager supports viewing information and manifests of installation packages such as APK/APKS/XAPK/AAB
* `Feature` File manager supports batch renaming files and folders through the Batch Rename plugin, with new name previews, undo and rename history (entry: multi-select toolbar/folder menu/the "More" menu of the rename dialog)
* `Feature` "Run with AutoJs4" and "Run with AutoJs4 and compare" options in the file manager script menu, for running scripts with the AutoJs4 engine and comparing results (requires the AutoJs4 Runtime plugin)
* `Feature` Code editor supports the Ace editor through the Ace Editor plugin, providing code completion, parameter hints, hover documentation, diagnostics and a shortcut panel, with the editor engine selectable in settings
* `Feature` Code editor supports previewing layouts of ui mode scripts inside the editor, jumping to the source code when a widget in the preview is tapped (entry: the "Preview" switch on the toolbar)
* `Feature` Bottom log panel in the code editor, with script start/stop and navigation to stack frame source code (by [M17764017422](https://github.com/M17764017422)) _[`pr #502`](https://github.com/SuperMonster003/AutoJs6/pull/502)_
* `Feature` Code editor supports a dedicated settings page, immersive full-screen mode and file encoding conversion, with an info bar showing the cursor position and encoding
* `Feature` Layout analysis adds a search bar and "Copy as selector", supports saving node trees for offline analysis, and "Generate code" supports more waiting modes, actions and the Flow style
* `Feature` Theme colors support custom color libraries, which can be created, cloned, imported/exported and edited
* `Feature` Smart color libraries, for switching theme colors automatically by states such as night mode, time of day, sunrise/sunset and battery level, with built-in presets such as "Follow wallpaper"
* `Feature` Version history supports previews, diff comparison, manual snapshots and pinned versions, and the trash supports batch restore and content previews, both with configurable retention policies
* `Feature` Monthly/yearly/countdown scheduled tasks and conditions for ending repetition _[`issue #294`](https://github.com/SuperMonster003/AutoJs6/issues/294)_ _[`issue #537`](https://github.com/SuperMonster003/AutoJs6/issues/537)_
* `Feature` Project folders support creating scheduled tasks and broadcast tasks, and broadcast tasks add the "When mail arrives" type (requires the 3-Stamp Mail plugin)
* `Feature` "Screen color picker" tool in the home drawer (requires the 3-Color Picker plugin)
* `Feature` "Memory diagnostics" page in developer options, for viewing memory usage and scripts that have ended but have not been reclaimed, with hprof heap dump export (entry: Developer options > Memory diagnostics)
* `Feature` Developer options support viewing process exit records (Android 11+), with an "Allow Node.js scripts to use Inspector" switch for debugging Node.js scripts with breakpoints
* `Feature` Code generation model management page, supporting local import, on-demand download, multi-version management and official model updates (entry: Settings > Accessibility service > Code generation models)
* `Feature` Packaged apps support Node.js projects and scripts, requiring the Node.js Runtime plugin at runtime
* `Feature` Packaged apps support compiling TypeScript projects at build time, with optional encryption of the compiled output
* `Feature` Packaged app configuration supports showing or hiding logs and setting launcher shortcuts _[`issue #550`](https://github.com/SuperMonster003/AutoJs6/issues/550)_
* `Feature` QR code scanning, pairing confirmation and local network discovery for VSCode plugin connections (requires VSCode plugin 1.1.0+)
* `Feature` Remote file management and running scripts on the device from the VSCode plugin (requires VSCode plugin 1.1.0+)
* `Feature` Connection manager for client mode and server mode, with automatic reconnection after unexpected disconnections in client mode
* `Fix` Memory not being released after scripts end or some pages close, causing memory usage to keep growing with repeated runs (such as scripts using threads.start, timers, WebSocket, webview widgets or runtime.loadDex) _[`issue #548`](https://github.com/SuperMonster003/AutoJs6/issues/548)_
* `Fix` AutoJs6 and packaged apps crashing at startup, or version history and trash data failing to open, when data was written by a newer version (such as after a downgrade installation)
* `Fix` Issue where requesting screen capture permission on Android 14+ could crash the app due to foreground service startup failures _[`issue #516`](https://github.com/SuperMonster003/AutoJs6/issues/516)_
* `Fix` Issue where images.captureScreen threw a SecurityException on Android 14+ after the screen rotated or stayed still
* `Fix` Issue where repeated OCR calls across threads or files could request screen capture permission repeatedly _[`issue #551`](https://github.com/SuperMonster003/AutoJs6/issues/551)_
* `Fix` Issue where the Paddle OCR plugin service could not recover after disconnection or wake up automatically when not running _[`issue #515`](https://github.com/SuperMonster003/AutoJs6/issues/515)_ _[`issue #525`](https://github.com/SuperMonster003/AutoJs6/issues/525)_ _[`issue #517`](https://github.com/SuperMonster003/AutoJs6/issues/517)_
* `Fix` Issue where plugins that were not running could not be connected on some systems (such as ColorOS) and had to be activated manually in the Plugin Center
* `Fix` Issue where packaged apps could crash when using Paddle OCR and Rapid OCR in turn, and OCR was unavailable when multiple Paddle OCR plugin versions were selected
* `Fix` Issue where app.isInstalled/kill and other methods could not use package name arguments correctly _[`issue #495`](https://github.com/SuperMonster003/AutoJs6/issues/495)_
* `Fix` Issue where dialogs.multiChoice incorrectly converted multiple-choice results to strings _[`issue #518`](https://github.com/SuperMonster003/AutoJs6/issues/518)_
* `Fix` Issue where const declarations in loop bodies were not reassigned on each iteration (such as `const item = list[i]` in a for/while loop body always keeping the first value)
* `Fix` Incorrect behaviors of scopes, argument conversion and some built-in methods (such as Object.fromEntries and Object.defineProperty) in the Rhino engine _[`Rhino #2518`](https://github.com/mozilla/rhino/issues/2518)_
* `Fix` Issue where regular expressions using Unicode property escapes threw exceptions on Android 7.x
* `Fix` Issue where runtime.loadJar could not load class files compiled by newer Java versions, and runtime.loadDex/loadJar could fail on Android 7.x
* `Fix` Issue where await in coroutines did not throw on rejection, scripts were terminated when suspending again after resuming, and the Promise wait method blocked forever on script threads
* `Fix` Issue where calling shell-related methods on devices without Root access could freeze
* `Fix` Issue where the app could crash when a script dialog closed as its thread ended, or when a script was stopped while a child thread was still processing images
* `Fix` Issue where scripts occasionally did not end automatically after their child threads or timers finished, and occasional errors when stopping scripts with setInterval timers
* `Fix` Issue where ui.run, threads.disposable, blocking dialogs, gestures and similar methods occasionally returned early or blocked forever while waiting for results from other threads
* `Fix` Issue where position and size settings of the floating console depended on the call order, and dragging its title bar could stop working
* `Fix` Issue where console.log and similar methods printed string values in objects or arrays without single quotes, unlike the Auto.js 4 format
* `Fix` Issue where the insecure option of http requests could make later requests skip certificate validation, and HTTP requests in release builds could be blocked unexpectedly by the network security configuration
* `Fix` Issue where reading the response body in then callbacks of Promises returned by http.getAsync and similar methods threw a NetworkOnMainThreadException
* `Fix` Issue where the file chooser of WebView widgets in UI mode could not be opened
* `Fix` Issue where expressions in item templates of list/grid widgets in UI mode could not access the current item, leaving list items blank
* `Fix` Issue where attributes such as RelativeLayout alignment, paddingHorizontal/paddingVertical and scrollbars had no effect or broke layout loading, and UI scripts could exit unexpectedly in split-screen mode
* `Fix` Issue where regex arguments of selectors, contains selectors and result count limits behaved incorrectly, and exceptions thrown by global selector methods could not be caught with try/catch
* `Fix` Issue where UiObject#child/parent and similar methods could recurse infinitely, UiObject#clickBounds could end the script event loop unexpectedly, and widget searches could wait forever with findOnUiThread enabled
* `Fix` Issue where selector queries returned empty results and event callbacks stopped working after the accessibility service restarted, and the service state and start/stop behavior did not match the home drawer switch
* `Fix` Issue where the accessibility service could be interrupted unexpectedly when performing consecutive operations such as back _[`issue #527`](https://github.com/SuperMonster003/AutoJs6/issues/527)_
* `Fix` Issue where automator global actions could throw a NullPointerException on the first call, and the vertical coordinates of gestures were scaled incorrectly
* `Fix` Issue where the notification observer reported system notifications as toasts and missed notification events
* `Fix` Issue where currentPackage/currentActivity could return the package and Activity of a window that had already closed (such as the system UI or the launcher) (by [DeanTMaxim](https://github.com/DeanTMaxim)) _[`issue #570`](https://github.com/SuperMonster003/AutoJs6/issues/570)_ _[`pr #571`](https://github.com/SuperMonster003/AutoJs6/pull/571)_
* `Fix` Issue where some images methods could recycle images too early, leak native memory or crash the app with invalid arguments
* `Fix` Incorrect match results, coordinate precision and sorting of images.findImage/matchTemplate/matchFeatures, and incorrect results of images.invert/clip and similar methods
* `Fix` Issue where the hs algorithm of colors.isSimilar/images.detectColor returned wrong results, and colors.rgb/rgba could not handle decimal or percentage components
* `Fix` Issue where running scripts through external URIs, in the background or from Tasker lost the original path or extension, or failed to run _[`issue #545`](https://github.com/SuperMonster003/AutoJs6/issues/545)_ _[`issue #501`](https://github.com/SuperMonster003/AutoJs6/issues/501)_
* `Fix` Issue where scripts launched through intents with /sdcard paths could not be found on devices without the /sdcard link (such as Fire OS) (by [djbclark](https://github.com/djbclark)) _[`pr #558`](https://github.com/SuperMonster003/AutoJs6/pull/558)_
* `Fix` Issue where auto files run from the file manager, scheduled tasks or external intents were executed as JavaScript scripts
* `Fix` Issue where script projects did not run the entry specified in project.json, and scripts with a BOM were not read with their actual encoding
* `Fix` Issue where importing from external URIs could write outside the target folder or overwrite files with the same name due to improper file name handling
* `Fix` Issue where the file manager showed read failures as empty folders, flickered or reset the scroll position when returning to a page, and kept items highlighted in gray
* `Fix` Issue where restoring from version history or the trash could lose existing content, version history did not follow moved files, and both could not be accessed in multi-user environments
* `Fix` Issue where the code editor could lose the cursor, selection or unsaved content after the page was recreated, and the soft keyboard covered the content area
* `Fix` Issue where home drawer controls were clipped on narrow screens, and the app could crash when the home page closed or on multi-finger touches
* `Fix` Issue where an invalid stored value of "Keep screen on when in foreground" in the home drawer could crash the home page (by [djbclark](https://github.com/djbclark)) _[`pr #557`](https://github.com/SuperMonster003/AutoJs6/pull/557)_
* `Fix` Incorrect recent app package name and Activity information shown in the floating button menu _[`issue #529`](https://github.com/SuperMonster003/AutoJs6/issues/529)_
* `Fix` Issue where the floating button "Run script" dialog might not be restored after being minimized (attempted fix) _[`issue #500`](https://github.com/SuperMonster003/AutoJs6/issues/500)_
* `Fix` Issue where the Plugin Center could lose installed plugins, show a blank list or install the wrong variant when refreshing (such as choosing x86_64 packages on x86 devices)
* `Fix` Issue where plugins could not be enabled after authorization or a temporary connection failure, and the Offline Docs plugin could not be enabled again after being turned off
* `Fix` Issue where Shizuku-related features reported that the Shizuku service was unavailable on first use after updating AutoJs6
* `Fix` Issue where commands started through Shizuku (such as volume key listeners) kept running in the background and accumulated after AutoJs6 was force-stopped _[`issue #474`](https://github.com/SuperMonster003/AutoJs6/issues/474)_
* `Fix` Issue where RootAutomator could not be created with only Shizuku access, and the input event listener process did not exit after script recording ended
* `Fix` Issue where the "Use 'Volume Up' key to control script running" switch in Settings required restarting the app to take effect
* `Fix` Issue where canceling APK packaging reported a build failure, and signing certificate checks and signature detection on Android 9-11 behaved incorrectly
* `Fix` Issue where packaged apps could crash due to missing shell native libraries when runtime components were absent, and packaged UI scripts occasionally showed a blank page and exited at startup
* `Fix` Issue where installation could not be confirmed when installing APKs in the background
* `Fix` Issue where deleted files remained on the device when saving projects from the VSCode plugin _[`vscode-ext issue #29`](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension/issues/29)_
* `Fix` Issue where log processing could exhaust memory when receiving project archives from the VSCode plugin _[`issue #523`](https://github.com/SuperMonster003/AutoJs6/issues/523)_
* `Fix` Issue where stale VSCode plugin connections blocked log delivery so that new connections could not receive logs _[`issue #385`](https://github.com/SuperMonster003/AutoJs6/issues/385)_
* `Fix` Issue where update checks did not choose installation packages by the device ABI priority
* `Fix` Incorrect screen coordinate conversion (cXy/cYx/setScaleBases), and swapped device.width/height on devices whose natural orientation is landscape
* `Fix` Issue where wake locks held by device.keepAwake/keepScreenOn/keepScreenDim without a timeout were not released after scripts ended
* `Fix` Issue where module dependencies, the SDK and packaging template paths were resolved incorrectly when building the project with IntelliJ IDEA/Gradle
* `Improvement` Deferred initialization of noncritical components to improve app startup speed
* `Improvement` Permission dialogs no longer appear automatically at startup; when all-files access is missing, the home page shows a reminder with a direct authorization action
* `Improvement` Adapted the app and packaged apps to Android 17 and devices with 16 KB memory pages
* `Improvement` Trimmed dependencies, language resources and image resources in the installation package to reduce its size
* `Improvement` Improved multilingual display of the interface, exception messages and engine error messages
* `Improvement` Update checks get version and installation package information through the GitHub REST API
* `Improvement` The app includes release history in Simplified Chinese and English, with other languages fetched online and cached
* `Improvement` Pluginized offline project documentation (Offline Docs plugin) for independent installation and updates
* `Improvement` Pluginized the packaging template (APK Builder Template plugin), with template compatibility checks during packaging
* `Improvement` Pluginized functionality related to ML Kit OCR/ML Kit Barcode/Rapid OCR/OpenCV/Image Quantization
* `Improvement` Pluginized functionality related to OpenCC/Pinyin/Pinyin4j/MediaInfo
* `Improvement` APK installation now uses the installation dialog of the 3-Setup Installer plugin, falling back to the system installer when the plugin is unavailable; split APK containers such as APKS/XAPK require the plugin
* `Improvement` Improved online installation and updates, variant selection, sorting, plugin settings and release history in the Plugin Center, with smoother list loading and refreshing
* `Improvement` Official plugins are enabled by default after installation and follow the AutoJs6 theme color, night mode and language settings
* `Improvement` The Plugin Center temporarily pins newly installed plugins to the top and marks them as "Newly installed" or "Failed to enable"
* `Improvement` The floating button menu on the home Plugins tab shows the installation wizard and plugin libraries first, and long-pressing the floating button opens the Plugin Center
* `Improvement` Synchronized the Rhino engine with upstream, supporting new features such as new.target and Base64/Hex conversion of Uint8Array, with faster script startup and better compatibility
* `Improvement` Behaviors of destructuring, spread, optional chaining, Proxy/Reflect, BigInt and block-level function declarations in the Rhino engine now follow the ECMAScript specification
* `Improvement` The global Promise is now the built-in implementation of Rhino, adding Promise.any/withResolvers/try methods, with unhandled rejections reported as errors in the console
* `Improvement` Removed the built-in copies of com.stardust compatibility classes; class names referenced with the com.stardust prefix now map to the AutoJs6 implementations with the same names (see Project documentation > [AutoJs4 Runtime](https://supermonster003.github.io/AutoJs6-Documentation/#/autojs4Runtime))
* `Improvement` File logging now uses a built-in implementation, retaining documented configuration options and common PatternLayout formats; other Log4j APIs are no longer available
* `Improvement` ocr selects installed engines automatically in ML Kit/Paddle/Rapid order by default, and the Paddle engine supports choosing plugins by language (profile) and the useCls option for text direction classification
* `Improvement` pinyin/pinyin4j/opencc modules support custom pronunciation dictionaries, multiple romanization schemes, batch conversion and chained conversion
* `Improvement` images.matchTemplate/matchFeatures and related methods support more arguments, and multi-point color finding, template matching and feature matching are faster and more accurate
* `Improvement` images.captureScreen refreshes frames promptly when the screen is still, and images.requestScreenCapture requests sharing the entire screen only, so that captures match screen coordinates on Android 14+
* `Improvement` runtime.loadJar supports loading JAR files through the DEX Compiler plugin (experimental, off by default)
* `Improvement` KeyCode method improves argument compatibility and supports sending key codes with Shizuku access _[`issue #492`](https://github.com/SuperMonster003/AutoJs6/issues/492)_
* `Improvement` shell function supports the adb option, for running commands through Shizuku (compatible with Auto.js Pro)
* `Improvement` Accessibility service supports automatic enabling through Shizuku
* `Improvement` device.getAndroidId supports the useSystemId argument, for getting the system value through Shizuku/Root on Android 8.0+
* `Improvement` Restored console.rawInput/input methods, for reading text or evaluating expressions through the console input bar
* `Improvement` Unified action menu for the floating console, with resizing and settings for time, coloring, font size and transparency
* `Improvement` media.playMusic supports foreground playback, audio focus and notification controls
* `Improvement` Attributes that cannot be applied in native Android XML layouts are now skipped with a console warning instead of failing the whole layout
* `Improvement` Unified theme colors and menu layouts of the code editor, faster display when opening files, and the run button switches to a stop button after running a script
* `Improvement` Unified file preview and plugin action entries in the file manager, keeping the scroll position when the list refreshes
* `Improvement` Version history avoids duplicate snapshots, and restoring from the trash to a new path moves the version history along
* `Improvement` Layout hierarchy analysis supports attribute summaries, parent highlighting and selecting parent widgets level by level
* `Improvement` Renamed the "Connect to computer" group in the home drawer to "Remote connection"
* `Improvement` The floating button and related windows follow the app language and night mode
* `Improvement` Merged the light and dark window backgrounds of the default color library into a single "Background color" item with automatic follow or inversion options, keeping choices made before the upgrade
* `Improvement` Heartbeat checks and data length validation for VSCode plugin connections _[`issue #333`](https://github.com/SuperMonster003/AutoJs6/issues/333)_ _[`issue #523`](https://github.com/SuperMonster003/AutoJs6/issues/523)_
* `Improvement` Files saved from the VSCode plugin can keep their relative folder structure in the working directory _[`vscode-ext issue #37`](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension/issues/37)_
* `Improvement` Added sample code for 3-Block Compose, speech, automation flows, console interaction and e-book operations
* `Improvement` Gradle builds match compatible Kotlin/KSP/AGP/R8 versions dynamically, and platform compatibility data moved to the AutoJs6-Gradle-Platform-Versions project
* `Dependency` Modularized Android AXML
* `Dependency` Modularized Android ARSC Editor
* `Dependency` Modularized APK Signer
* `Dependency` Modularized APK Verifier
* `Dependency` Modularized ARSCLib version 1.3.8
* `Dependency` Modularized Image Quantization version 2.17.0
* `Dependency` Modularized OpenCV version 4.8.0
* `Dependency` Added juniversalchardet version 2.0.4
* `Dependency` Added AndroidX AsyncLayoutInflater version 1.1.0
* `Dependency` Added AndroidX Test Ext JUnit version 1.3.0
* `Dependency` Added ZXing Android Embedded version 4.3.0
* `Dependency` Added Android Hidden API Bypass version 6.1
* `Dependency` Added NDK version 28.2.13676358 and CMake version 3.22.1
* `Dependency` Replaced Desugar JDK Libs version 2.1.5 with Desugar JDK Libs NIO version 2.1.5
* `Dependency` Upgraded Android SDK version 36 -> 37
* `Dependency` Upgraded Gradle 9 version 9.4.0 -> 9.7.1
* `Dependency` Upgraded AndroidX Lifecycle version 2.6.2 -> 2.9.4
* `Dependency` Upgraded AndroidX SavedState version 1.2.1 -> 1.3.2
* `Dependency` Upgraded AndroidX Emoji2 version 1.3.0 -> 1.4.0
* `Dependency` Upgraded AndroidX Window version 1.0.0 -> 1.5.0
* `Dependency` Upgraded Rhino version 2.0.0-SNAPSHOT (upstream snapshot 2025/12/22 -> 2026/10/31)
* `Dependency` Removed Android Annotations version 4.8.0
* `Dependency` Removed Android dx version 1.14
* `Dependency` Removed AndroidX AppCompat (Legacy) version 1.0.2
* `Dependency` Removed AndroidX MultiDex version 2.0.1
* `Dependency` Removed Apache Commons Lang3 version 3.18.0
* `Dependency` Removed APK Parser local module
* `Dependency` Removed Commons IO version 2.8.0
* `Dependency` Removed Flexmark Java HTML to Markdown version 0.64.8
* `Dependency` Removed GitHub API version 1.306
* `Dependency` Removed Glide KSP version 5.0.5
* `Dependency` Removed ICU4J version 77.1
* `Dependency` Removed Jackson DataBind version 2.13.4.2
* `Dependency` Removed Jaredrummler Android Device Names version 2.1.1
* `Dependency` Removed JavaMail for Android local library
* `Dependency` Removed JCIP Annotations version 1.0
* `Dependency` Removed Jieba Analysis version 1.0.3-SNAPSHOT (modified)
* `Dependency` Removed JUnit Jupiter version 5.13.4
* `Dependency` Removed Log4j version 1.2.17
* `Dependency` Removed Android Logging Log4j version 1.0.3
* `Dependency` Removed MLKit Barcode Scanning version 17.3.0
* `Dependency` Removed MLKit Text Recognition Chinese version 16.0.1
* `Dependency` Removed OpenCC version 1.2.2
* `Dependency` Removed Pinyin4j version 2.5.1
* `Dependency` Removed Rapid OCR local library
* `Dependency` Removed Retrofit2 Converter Gson version 3.0.0
* `Dependency` Removed Retrofit2 Kotlin Coroutines Adapter version 0.9.2
* `Dependency` Removed Spongy Castle Prov version 1.58.0.0
* `Dependency` Removed Tiny Sign version 0.9

# v6.7.0

###### 2026/03/14

* `Feature` Plugin Center feature, supporting plugin install/uninstall/update and related operations (entry: home drawer button/home tab)
* `Feature` Launcher shortcuts in the Settings page now include the "Plugins" option, for jumping to the Plugin Center page via a shortcut
* `Feature` Version History feature, supporting viewing/restoring history versions of editable files (entry: home drawer button/file manager menu/code editor menu)
* `Feature` "Multi-function Keyboard" > "Symbol Settings" menu item in the code editor, supporting symbol editing and creating/importing/exporting symbols by configuration level
* `Feature` Trash feature, supporting viewing/restoring deleted files/folders (entry: home drawer button)
* `Feature` Paddle OCR (PP-OCRv5) plugin, for optical character recognition
* `Feature` cvt module, for data unit conversion (see Project Docs > [Unit Conversion](https://supermonster003.github.io/AutoJs6-Documentation/#/cvt))
* `Feature` cvt.bytes method, for byte data unit conversion (see Project Docs > [Unit Conversion](https://supermonster003.github.io/AutoJs6-Documentation/#/cvt))
* `Feature` fmt module, for data formatting (see Project Docs > [Formatting](https://supermonster003.github.io/AutoJs6-Documentation/#/fmt))
* `Feature` fmt.bytes method, for byte data formatting (see Project Docs > [Formatting](https://supermonster003.github.io/AutoJs6-Documentation/#/fmt))
* `Feature` zip module, for file compression and extraction operations (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (see Project Docs > [Zip](https://supermonster003.github.io/AutoJs6-Documentation/#/zip))
* `Feature` mediainfo module, for viewing detailed information of media files (see Project Docs > [Media Info](https://supermonster003.github.io/AutoJs6-Documentation/#/mediainfo))
* `Feature` s13n.bytes method, for standardizing byte data (see Project Docs > [Standardization](https://supermonster003.github.io/AutoJs6-Documentation/#/s13n))
* `Feature` app.isDualInstalled method, for detecting whether a dual-installed app is installed (requires Shizuku or Root permission) _[`issue #450`](https://github.com/SuperMonster003/AutoJs6/issues/450)_
* `Feature` device.getSharedDeviceId method, for obtaining a unified shared device ID across apps _[`issue #455`](https://github.com/SuperMonster003/AutoJs6/issues/455)_
* `Feature` device.setPointerLocation and other Toggleable series methods, for setting or getting the pointer location system setting _[`issue #381`](https://github.com/SuperMonster003/AutoJs6/issues/381)_
* `Feature` dialogs.build method now supports textAllCaps/(positive/negative/neutral)TextAllCaps option parameters, for controlling whether button texts are all uppercase
* `Feature` images.loadAsync method, for asynchronously fetching network image resources _[`issue #327`](https://github.com/SuperMonster003/AutoJs6/issues/327)_
* `Feature` ui.getNavigationBarHeight method/navigationBarHeight property (getter), for getting navigation bar height _[`issue #456`](https://github.com/SuperMonster003/AutoJs6/issues/456)_
* `Feature` ui.getVisible(Status/Navigation)BarHeight method/visible(Status/Navigation)BarHeight property (getter), for obtaining the visible height of the status bar or navigation bar _[`issue #456`](https://github.com/SuperMonster003/AutoJs6/issues/456)_
* `Feature` http.put/del(ete)/head methods, for sending network requests with different HTTP methods
* `Feature` http.getAsync/postAsync/requestAsync and related methods, for asynchronously sending network requests _[`issue #423`](https://github.com/SuperMonster003/AutoJs6/issues/423)_
* `Feature` body objects returned by http module request-related methods now include stream/saveToFile/close and related methods _[`issue #452`](https://github.com/SuperMonster003/AutoJs6/issues/452)_
* `Feature` http module request-related methods now support cache control option parameters (cacheBody/bodyCacheThresholdBytes)
* `Feature` http module request-related methods now support insecure option parameters (isInsecure/insecure), for ignoring certificate-related exceptions _[`issue #417`](https://github.com/SuperMonster003/AutoJs6/issues/417)_
* `Feature` http module request-related methods now support the options.client option, for configuring OkHttpClient.Builder (such as followRedirects) _[`issue #454`](https://github.com/SuperMonster003/AutoJs6/issues/454)_
* `Feature` auto.state property (getter) and shizuku.state property (getter), for obtaining accessibility service status and Shizuku service status
* `Feature` UiObject#isShifted method, for detecting control position changes _[`issue #469`](https://github.com/SuperMonster003/AutoJs6/issues/469)_
* `Feature` UiObject#snapshot method, for capturing the current state of a control _[`issue #469`](https://github.com/SuperMonster003/AutoJs6/issues/469)_
* `Feature` Equivalent series selectors (UiSelector#id/text/...) and contains series selectors (UiSelector#xxxContains) now support regular expression parameters
* `Feature` Regular expression parameters of selectors now support flags (i, m, s, u)
* `Feature` runtime.(set/is)JavaPrimitiveWrap methods, for setting or getting Java primitive wrapping strategy _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `Feature` autojs.restart/exit methods, for restarting or exiting AutoJs6 and running a specified script after restart _[`issue #460`](https://github.com/SuperMonster003/AutoJs6/issues/460)_
* `Feature` engines.myEngine().getStartTime() method, for getting the script engine startup timestamp _[`issue #449`](https://github.com/SuperMonster003/AutoJs6/issues/449)_
* `Feature` crash global method, for testing the crash report page
* `Feature` structuredClone global method, for deep-cloning JavaScript objects (see [MDN](https://developer.mozilla.org/zh-CN/docs/Web/API/Window/structuredClone))
* `Feature` Regular expressions now support lookbehind assertion syntax _[`issue #464`](https://github.com/SuperMonster003/AutoJs6/issues/464)_
* `Feature` File manager now includes "Move to" and "Copy to" menu items, supporting operation abort and progress status display
* `Feature` Home drawer now includes the "Pointer Location" tool
* `Feature` Home drawer now includes the "All Files Access" switch
* `Feature` "Show UI from Background" switch in the home drawer (for Xiaomi/Vivo devices)
* `Feature` Settings page now includes the "Java Primitive Wrap" option _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `Feature` Settings page now includes the "Scheduled Task Engine" option, supporting AlarmManager/WorkManager/JobScheduler _[`issue #457`](https://github.com/SuperMonster003/AutoJs6/issues/457)_ _[`issue #434`](https://github.com/SuperMonster003/AutoJs6/issues/434)_ _[`issue #449`](https://github.com/SuperMonster003/AutoJs6/issues/449)_ _[`issue #388`](https://github.com/SuperMonster003/AutoJs6/issues/388)_ _[`issue #378`](https://github.com/SuperMonster003/AutoJs6/issues/378)_ _[`issue #163`](https://github.com/SuperMonster003/AutoJs6/issues/163)_ _[`issue #53`](https://github.com/SuperMonster003/AutoJs6/issues/53)_ _[`issue #21`](https://github.com/SuperMonster003/AutoJs6/issues/21)_
* `Feature` Settings page now includes the "App Launcher Icon" option, supporting adaptive icons/transparent background icons _[`issue #405`](https://github.com/SuperMonster003/AutoJs6/issues/405)_
* `Feature` Settings page now includes the "Restart Strategy" option, for configuring whether the home drawer restart button uses the fast restart strategy
* `Feature` Settings page now includes the "Screen Capture Permission Request Delay" option, for preventing the permission request window from blocking the screen
* `Feature` Packaged apps now support auto-start on boot, with a switch added on the configuration page
* `Feature` Packaged apps now support app shortcuts (log page/settings page)
* `Feature` Packaged app configuration page now includes undo/redo/save buttons
* `Feature` Packaged app configuration page now includes a profile mechanism, supporting profile creation/modification/deletion/import/export _[`issue #483`](https://github.com/SuperMonster003/AutoJs6/issues/483)_
* `Feature` Scrapers tool (run-scrapers.mjs), for automatically updating Gradle build data and README common data and templates
* `Feature` Gradle Wrapper switcher tool (gradle-wrapper-switcher), for switching local Gradle major versions (such as Gradle 8.x and Gradle 9.x)
* `Fix` Incorrect parameter count and type restrictions for the notice method _[`issue #462`](https://github.com/SuperMonster003/AutoJs6/issues/462)_
* `Fix` Issue where the ui.R property (getter) could not be used properly
* `Fix` Issue where exceptions raised in ui.post callback parameters could fail silently
* `Fix` Issue where global methods such as isJavaClass/isJavaPackage were invalid
* `Fix` Issue where the timeout parameter of timers.keepAlive did not work
* `Fix` Issue where floaty.window/rawWindow methods could not accept string parameters _[`issue #467`](https://github.com/SuperMonster003/AutoJs6/issues/467)_
* `Fix` Issue where floaty.rawWindow could display some controls incorrectly due to an incorrect context being passed
* `Fix` Issue where util.isString method was invalid
* `Fix` Issue where util.class[Name]/getClass[Name] could return incorrect results
* `Fix` Issue where util.java.array could not properly use type parameters such as Boolean
* `Fix` Issue where objects returned by threads.disposable() could be unexpectedly boxed when accessing stored data _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `Fix` Issue where style options of the floating log window could not reset properly when console.build was called multiple times
* `Fix` Issue where (title/content)BackgroundColor options of console.build could override transparency or tint options _[`issue #458`](https://github.com/SuperMonster003/AutoJs6/issues/458)_
* `Fix` Issue where in server mode, actions such as screen rotation or language switching that recreated the Activity caused the VSCode console to stop outputting logs _[`issue #385`](https://github.com/SuperMonster003/AutoJs6/issues/385)_
* `Fix` Issue where console/toast and related methods could lose trailing zeros when displaying Java Double values
* `Fix` Issue where console/toast and related methods could not display BigInt values
* `Fix` Issue where the toast method could cause memory leaks due to holding a strong reference to the Toast instance
* `Fix` Issue where some global objects could lose JavaScript prototype properties and methods
* `Fix` Issue where the this object could point incorrectly when JavaScript expressions were used as attribute values in XML syntax
* `Fix` Issue where the linkify option parameter of dialogs.build did not work
* `Fix` Issue where dialogs.build could break original data in object parameters
* `Fix` Incorrect internal frame rate calculation in the setMaxFps method of the canvas element control
* `Fix` Incorrect width calculation when images.concat performed vertical concatenation
* `Fix` Issue where canceling authorization in images.requestScreenCapture could crash the app
* `Fix` Issue where screenshots obtained by images.captureScreen could have incorrect orientation or black border padding _[`issue #337`](https://github.com/SuperMonster003/AutoJs6/issues/337)_
* `Fix` Issue where 1 could be incorrectly parsed as a percentage when some images-related methods used region parameters
* `Fix` Issue where the oneShot flag could fail when exceptions occurred in some images-related methods _[`issue #372`](https://github.com/SuperMonster003/AutoJs6/issues/372)_
* `Fix` Issue where some images-related methods could cause memory leaks _[`issue #372`](https://github.com/SuperMonster003/AutoJs6/issues/372)_
* `Fix` Issue where images.save and ImageWrapper#saveTo could not properly write files when the input path did not exist
* `Fix` Issue where ImageWrapper#recycle failed to recycle image resources
* `Fix` Issue where some overloaded ocr methods might not work properly
* `Fix` Issue where results obtained by ocr.detect might not match ocr.mode _[`issue #468`](https://github.com/SuperMonster003/AutoJs6/issues/468)_
* `Fix` Issue where ML Kit OCR could not initialize properly on some devices (tentative fix) _[`issue #8`](https://github.com/SuperMonster003/AutoJs6/issues/8#issuecomment-3117061768)_
* `Fix` Issue where accessibility events registered by auto.registerEvent could be mistakenly cleared by other scripts _[`issue #466`](https://github.com/SuperMonster003/AutoJs6/issues/466)_ _[`issue #343`](https://github.com/SuperMonster003/AutoJs6/issues/343#issuecomment-3263953918)_
* `Fix` Issue where UiObject#child could throw ArrayIndexOutOfBoundsException on Android 10 _[`issue #416`](https://github.com/SuperMonster003/AutoJs6/issues/416)_
* `Fix` Issue where built-in module method calls could run into inconsistent Rhino context problems
* `Fix` Issue where creating a large number of floating windows in scripts could leave residual windows after script exit
* `Fix` Issue where project.json configuration parameters might not be parsed properly when running a project
* `Fix` Issue where the excludedDirs parameter in project.json could cause configuration parsing failure during project packaging _[`issue #428`](https://github.com/SuperMonster003/AutoJs6/issues/428)_
* `Fix` Issue where packaged apps could not properly use Paddle OCR and Rapid OCR features
* `Fix` Issue where key values in packaged app configuration file project.json could be modified unexpectedly
* `Fix` Issue where checkbox icons could flicker when scrolling the "Required Permissions" list on the packaged app configuration page
* `Fix` Issue where packaging might not work properly on Android 7.x
* `Fix` Issue where original key names could be modified when saving script project configuration files
* `Fix` Issue where very large build version codes or build times in script project configuration files could crash the app
* `Fix` Issue where frequent fetching or rebuilding of ImageReader could crash the app due to no available frame in the buffer
* `Fix` Issue where the input event observer InputEventObserver could cause noticeable app startup lag
* `Fix` Issue where Shizuku user service processes did not terminate properly and accumulated _[`issue #474`](https://github.com/SuperMonster003/AutoJs6/issues/474)_
* `Fix` Issue where statistics on the Release History page could be displayed incompletely on some systems due to font differences
* `Fix` Issue where file manager function buttons could not properly receive click events on some devices (tentative fix) _[`issue #465`](https://github.com/SuperMonster003/AutoJs6/issues/465)_
* `Fix` Issue where the app could crash when pressing the back button or switching tabs after displaying file manager search results
* `Fix` Issue where the UI did not refresh automatically after deleting project folders in the file manager
* `Fix` Issue where blank lines in the code editor displayed box glyphs on some devices (tentative fix)
* `Fix` Issue where the soft keyboard could block text content in the code editor
* `Fix` Issue where code content could still be edited in read-only mode in the code editor
* `Fix` Issue where tapping the title area or some menu items in read-only mode in the code editor could crash the app
* `Fix` Issue where loading large files in the code editor could crash the app (tentative fix)
* `Fix` Abnormal initialization of function button states when the code editor automatically opened a new file
* `Fix` Issue where putting the app in background while editing a file in the code editor could crash the app
* `Fix` Issue where tapping the fx button in the code editor on Android 15+ could not show the quick panel for module functions (tentative fix)
* `Fix` Issue where ErrorDialogActivity could fail to start properly or disappear automatically in a short time _[`issue #479`](https://github.com/SuperMonster003/AutoJs6/issues/479)_ _[`issue #471`](https://github.com/SuperMonster003/AutoJs6/issues/471)_ _[`issue #414`](https://github.com/SuperMonster003/AutoJs6/issues/414)_ _[`issue #340`](https://github.com/SuperMonster003/AutoJs6/issues/340#issuecomment-2973485826)_
* `Fix` Incorrect accepted parameter types for the Canvas constructor _[`issue #402`](https://github.com/SuperMonster003/AutoJs6/issues/402)_
* `Fix` Issue where copying detailed information on the crash report page did not work
* `Fix` Issue where custom back navigation logic stopped working on Android 16+, causing abnormal back behavior
* `Fix` Issue where the app could crash when task panel list items changed frequently
* `Fix` Issue where navigation bar foreground color could behave abnormally with night mode when using "three-button" gesture navigation
* `Fix` Issue where the APK file type information dialog might fail to obtain app name and SDK information
* `Fix` Issue where in client mode, disconnecting and reconnecting shortly after connecting could lead to handshake timeout and make reconnection difficult
* `Fix` Issue where in client mode, actions such as screen rotation or language switching that recreated the Activity always caused AutoJs6 to reconnect
* `Fix` Issue where connecting to the VSCode plugin in multiple ways at the same time could multiply the number of printed logs
* `Fix` Issue where code generation on the layout analysis page could fail for collection controls (tentative fix) _[`issue #328`](https://github.com/SuperMonster003/AutoJs6/issues/328)_
* `Fix` Issue where the "Use 'Volume Down' Key to Control Recording" switch on the Settings page did not work _[`issue #480`](https://github.com/SuperMonster003/AutoJs6/issues/480)_
* `Fix` Issue where the Xiaomi device "Display over other apps" switch could jump to the wrong settings page
* `Fix` Issue where coordinate values in code files generated by script recording might not match actual screen pixel values _[`issue #480`](https://github.com/SuperMonster003/AutoJs6/issues/480)_
* `Fix` Issue where the first recorded action (such as tap or swipe) in code files generated by script recording was always ignored
* `Fix` Issue where background file operations from the floating button "Run Script" dialog could crash the app
* `Fix` Issue where the floating button state could reset when re-entering the home page after the home Activity lifecycle ended
* `Fix` Issue where after aborting update download, network packets could still continue downloading in the background (tentative fix)
* `Fix` Issue where the Rebuild Project task could not complete properly when isCleanup[Paddle/Rapid]Ocr option was enabled in build tools
* `Improvement` Pluginized Paddle OCR (PP-OCRv3) related features _[`issue #334`](https://github.com/SuperMonster003/AutoJs6/issues/334)_ _[`issue #331`](https://github.com/SuperMonster003/AutoJs6/issues/331)_ _[`issue #325`](https://github.com/SuperMonster003/AutoJs6/issues/325)_
* `Improvement` Enhanced compatibility of runtime.loadJar method (by [LYS86](https://github.com/LYS86)) _[`pr #475`](https://github.com/SuperMonster003/AutoJs6/pull/475)_
* `Improvement` Improved compatibility of ui.getStatusBarHeight method/statusBarHeight property (getter) to a certain extent
* `Improvement` console.log and related methods now support displaying detailed information when printing global objects (images, app, ocr, etc.)
* `Improvement` When printing huge data through console-related methods, some content is properly omitted according to upper limits to reduce print time
* `Improvement` Initial countdown value of the console floating window increased from 6 seconds to 9 seconds
* `Improvement` Internal implementation of the console floating window is now lock-free and queue-based, improving parameter setting efficiency and success rate
* `Improvement` Background color behavior-related APIs (alpha/tint/base color) of the console floating window now better align with Android design conventions _[`issue #458`](https://github.com/SuperMonster003/AutoJs6/issues/458)_
* `Improvement` dialogs.build method now supports native MaterialDialog.Builder option parameters
* `Improvement` dialogs.build method now supports loose string matching for animation/linkify option parameters
* `Improvement` Improved stability and consistency of screen orientation and size data obtained through the device.rotation/orientation/width/height properties
* `Improvement` Improved execution efficiency and compatibility of app.launchDual/startDualActivity and related methods
* `Improvement` android.graphics.Paint#setColor now properly parses color parameters such as ColorInt/ColorHex/ColorName
* `Improvement` Exception messages for argument types of built-in module-related methods now include type summary information
* `Improvement` Built-in modules (dayjs/cheerio/i18n) now use global lazy loading instead of script execution mode
* `Improvement` Optimized menu collapse timing when tapping menu items after expanding the floating button in the file manager
* `Improvement` File manager/task panel now supports showing file/task count statistics
* `Improvement` When saving files fails in the code editor, they are automatically saved as drafts and support Save As to a new file
* `Improvement` Improved smoothness to a certain extent when loading large files in the code editor
* `Improvement` Code editor "Find/Replace" now supports state persistence and real-time display of search count information
* `Improvement` When prompting to save in the code editor, it now ensures saving succeeds before exiting the editor to reduce save failure rate
* `Improvement` State of the code editor save button now better matches user expectations
* `Improvement` Code editor now supports long-press functionality for keys such as "-", "=", "(", "[", "{", "<"
* `Improvement` Packaged app build process dialog now includes an "Abort" button
* `Improvement` Improved display behavior of the packaged app build process dialog and added elapsed time statistics
* `Improvement` When installing packaged apps with new configuration, related configuration of the old app will be overwritten
* `Improvement` Packaged app configuration page now checks required permissions by default (WAKE_LOCK/INTERNET/WRITE_EXTERNAL_STORAGE/...) _[`issue #397`](https://github.com/SuperMonster003/AutoJs6/issues/397)_
* `Improvement` Packaged app configuration page now supports reading/configuring more options (show logs on launch/show splash screen on launch/splash slug text/...)
* `Improvement` Packaged app settings page now includes a foreground service switch _[`issue #406`](https://github.com/SuperMonster003/AutoJs6/issues/406)_
* `Improvement` Key name conflict detection added when saving script project configuration files to prevent ambiguous keys
* `Improvement` Crash report page now supports pinch-to-zoom font resizing and adds common function buttons
* `Improvement` App launcher icons now support adaptive icon features _[`issue #405`](https://github.com/SuperMonster003/AutoJs6/issues/405)_
* `Improvement` Rhino engine now falls back to raw reflection types when generic signature parsing fails, improving reflective method availability on lower Android versions
* `Improvement` Divider lines added to switch-type items in the home drawer; tapping the title text area now shows detail dialogs and supports quick jump to system settings when needed
* `Improvement` When starting or restarting AutoJs6, tapping the title text area of "Client Mode" in the home drawer now supports aborting an ongoing connection attempt
* `Improvement` Client mode now supports connecting via IPv6 addresses and domain names
* `Improvement` Client mode now supports detection prompts for special-purpose IPv4 addresses (loopback/broadcast/multicast/reserved/...)
* `Improvement` Client mode now supports connection status display and management (correct address/abort connection)
* `Improvement` Server mode now supports showing the number of connected clients
* `Improvement` Reading notification permission now supports automatic reconnect mechanism ([requestRebind](https://developer.android.com/reference/android/service/notification/NotificationListenerService#requestRebind(android.content.ComponentName))) to improve stability of notification-listening related features
* `Improvement` Floating button now improves safety when launching Activities from background to avoid app crashes
* `Improvement` Floating button "More" dialog now uses asynchronous data loading for smoother display
* `Improvement` Floating button "Run Script" dialog now includes a "Home" menu item
* `Improvement` Floating button "Run Script" dialog now supports minimization and state restoration, and does its best to keep the window resident or restore it automatically
* `Improvement` Script recording and playback now support Shizuku permission (playback smoothness may be somewhat affected) _[`issue #320`](https://github.com/SuperMonster003/AutoJs6/issues/320)_
* `Improvement` Theme color settings page now uses a fast positioning method when locating theme colors to improve efficiency
* `Improvement` Replaced deprecated [LocalBroadcastManager](https://developer.android.com/jetpack/androidx/releases/localbroadcastmanager) with [LiveData](https://developer.android.com/topic/libraries/architecture/livedata) and [SharedFlow](https://developer.android.com/kotlin/flow/stateflow-and-sharedflow)
* `Improvement` Gradle build scripts now improve extraction efficiency for 7z files
* `Improvement` Gradle build scripts now support obtaining detailed Android Studio IDE version (such as "2025.1.4.7")
* `Improvement` Gradle build scripts now support automatically generating data required by VersionCodesList class to reduce script startup delay
* `Improvement` Use [Version Catalogs](https://developer.android.com/build/migrate-to-catalogs) to centrally manage Gradle dependency and plugin versions
* `Improvement` Modularized Gradle build scripts, moved shared build logic into build-logic, and abstracted it as convention plugins
* `Improvement` Use Gradle convention plugins to simplify loading logic of local AAR libraries
* `Improvement` Removed the "android.enableJetifier=true" Gradle option to adapt to Gradle 9
* `Improvement` Use [Toolchain](https://docs.gradle.org/current/userguide/toolchains.html) instead of sourceCompatibility/targetCompatibility to reduce build environment differences
* `Dependency` Modularized Expandable Layout version 1.6.0
* `Dependency` Modularized Expandable RecyclerView version 3.0.0-RC1
* `Dependency` Modularized RecyclerView Flexible Divider version 1.4.0
* `Dependency` Localized Root Shell version 1.6
* `Dependency` Added AndroidX Activity (KTX) version 1.12.2
* `Dependency` Added AndroidX Core (KTX) version 1.15.0
* `Dependency` Added AndroidX Work Runtime version 2.11.0
* `Dependency` Added AndroidX Interpolator version 1.0.0
* `Dependency` Added Room RxJava2 version 2.8.1
* `Dependency` Upgraded Android SDK version 35 -> 36
* `Dependency` Upgraded Gradle 8 version 8.14 -> 8.14.4
* `Dependency` Upgraded Gradle 9 version 8.14 -> 9.4.0
* `Dependency` Upgraded Rhino version 1.8.1-SNAPSHOT -> 2.0.0-SNAPSHOT
* `Dependency` Upgraded Desugar JDK Libs version 2.0.4 -> 2.1.5
* `Dependency` Upgraded Android Material version 1.12.0 -> 1.13.0
* `Dependency` Upgraded AndroidX AppCompat version 1.7.0 -> 1.7.1
* `Dependency` Upgraded AndroidX Room version 2.7.1 -> 2.7.2
* `Dependency` Upgraded AndroidX WebKit version 1.13.0 -> 1.14.0
* `Dependency` Upgraded Material Progressbar version 1.4.2 -> 1.6.1
* `Dependency` Upgraded Apache Commons Lang3 version 3.16.0 -> 3.18.0
* `Dependency` Upgraded Retrofit2 Retrofit version 2.11.0 -> 2.12.0
* `Dependency` Upgraded Retrofit2 Converter Gson version 2.11.0 -> 2.12.0
* `Dependency` Upgraded Retrofit2 RxJava2 version 2.11.0 -> 2.12.0
* `Dependency` Upgraded Joda Time version 2.12.7 -> 2.14.0
* `Dependency` Upgraded Gson version 2.11.0 -> 2.13.1
* `Dependency` Upgraded ARSCLib version 1.3.1 -> 1.3.5
* `Dependency` Upgraded Jsoup version 1.19.1 -> 1.20.1
* `Dependency` Upgraded JUnit Jupiter version 5.10.3 -> 5.13.0
* `Dependency` Upgraded OpenCC version 1.2.0 -> 1.2.2
* `Dependency` Removed Android Support Annotation v7 version 28.0.0
* `Dependency` Removed Android Support AppCompat v7 version 28.0.0
* `Dependency` Removed Android Support RecyclerView v7 version 28.0.0

# v6.6.4

###### 2025/05/31

* `Hint` API change: ui.(status/navigation)BarAppearanceLight[By] -> ui.(status/navigation)BarIconLight[By]
* `Feature` util.dpToPx/spToPx/pxToDp/pxToSp methods for pixel unit conversion
* `Fix` Subtitles may be displayed incompletely when rotating the screen to landscape orientation
* `Fix` Some page content may be obscured by the side navigation bar when rotating to landscape
* `Fix` Incomplete status bar background tint area on some pages in Android 15 _[`issue #398`](https://github.com/SuperMonster003/AutoJs6/issues/398)_
* `Fix` Code editor might write files with low-confidence encoding causing decoding errors (attempted fix)
* `Improvement` Improved layout adaptability on the About app and developer page and removed unnecessary layout categories
* `Improvement` README.md build section added multiple methods to help locate the target settings page _[`issue #404`](https://github.com/SuperMonster003/AutoJs6/issues/404)_
* `Dependency` Added AndroidX ConstraintLayout version 2.2.1

# v6.6.3

###### 2025/05/27

* `Feature` Release history feature: view multi-language release changelogs and statistics
* `Feature` timers.keepAlive method (now global) for keeping the script alive
* `Feature` Event listeners such as engines.on('start/stop/error', callback) for global engine events
* `Feature` images.detectMultiColors method for multi-point color verification _[`issue #374`](https://github.com/SuperMonster003/AutoJs6/issues/374)_
* `Feature` images.matchFeatures / detectAndComputeFeatures methods: full-resolution image matching (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) _[`issue #366`](https://github.com/SuperMonster003/AutoJs6/issues/366)_
* `Feature` images.compressToBytes method to compress an image and generate a byte array
* `Feature` images.downsample method, for image downsampling and returning a new ImageWrapper object
* `Feature` ui.keepScreenOn method to keep the device screen on while a UI page is focused
* `Feature` ui.root property (getter) to obtain the "window content root container" node of the UI layout
* `Feature` webview element now supports JsBridge-based web page layouts (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) [see Sample Code > Layout > Interactive HTML / Vue2 + Vant (SFC)] _[`issue #281`](https://github.com/SuperMonster003/AutoJs6/issues/281)_
* `Feature` Layout Inspector supports hiding controls (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #371`](https://github.com/SuperMonster003/AutoJs6/pull/371)_ _[`issue #355`](https://github.com/SuperMonster003/AutoJs6/issues/355)_
* `Fix` Online docs in the Home > Docs tab and Docs activity may be covered by the system navigation bar
* `Fix` Clicking Toolbar buttons on some pages could accidentally trigger the title click event
* `Fix` Blank lines in the code editor showed box glyphs on some devices (tentative fix)
* `Fix` Color-picker dialog in the theme-color settings page could stack infinitely
* `Fix` Status-bar background color on some Android 15 pages could not follow the theme color dynamically
* `Fix` Volume-up key failed to stop all scripts when the accessibility service was disabled
* `Fix` IME overlay issue when editing custom broadcast content in the Scheduled Tasks page
* `Fix` Controls inside webview elements could not activate the soft keyboard properly
* `Fix` APK file info dialog might fail to obtain app name and SDK info
* `Fix` File-manager sample code might fail to auto-load child directory contents when entering a project folder
* `Fix` Top content of UI mode on Android 15 was covered by the status bar
* `Fix` dialogs module could not use the customView property _[`issue #364`](https://github.com/SuperMonster003/AutoJs6/issues/364)_
* `Fix` Expression parameter of dialogs.input might not return the execution result
* `Fix` Using JavaAdapter led to a ClassLoader stack overflow _[`issue #376`](https://github.com/SuperMonster003/AutoJs6/issues/376)_
* `Fix` console.setContentTextColor caused log text color to lose its default value _[`issue #346`](https://github.com/SuperMonster003/AutoJs6/issues/346)_
* `Fix` console.setContentBackgroundColor could not accept color-name arguments _[`issue #384`](https://github.com/SuperMonster003/AutoJs6/issues/384)_
* `Fix` images.compress implementation corrected: now changes encoding quality instead of pixel down-sampling
* `Fix` images.resize method did not work properly
* `Fix` engines.all could trigger ConcurrentModificationException _[`issue #394`](https://github.com/SuperMonster003/AutoJs6/issues/394)_
* `Fix` Incorrect date formats in some languages within README.md
* `Fix` Gradle build could fail due to invalid library archive length _[`issue #389`](https://github.com/SuperMonster003/AutoJs6/issues/389)_
* `Improvement` Added gradient separators to the Layout Inspector menu for lightweight grouping
* `Improvement` project.json now supports a permissions option for script projects (by [wirsnow](https://github.com/wirsnow)) _[`pr #391`](https://github.com/SuperMonster003/AutoJs6/pull/391)_ _[`issue #362`](https://github.com/SuperMonster003/AutoJs6/issues/362)_
* `Improvement` Automatically read and check declared permissions of installed apps when packaging a single file _[`issue #362`](https://github.com/SuperMonster003/AutoJs6/issues/362)_
* `Improvement` Expanded theme-color adaptation scope; supports more widget types
* `Improvement` Adaptive drawer width on the Home page for landscape / ultra-wide screens
* `Improvement` Added horizontal and small-screen layouts for About App & Developer pages
* `Improvement` Settings-page dialogs now offer a "Use default value" menu option
* `Improvement` Floating Action Button in File Manager auto-hides when tapping elsewhere
* `Improvement` Asynchronous loading significantly improves File Manager list scrolling smoothness
* `Improvement` Code formatter now supports operators such as `??`, `?.`, `??=`
* `Improvement` Code editor supports reading and writing files encoded in GB18030 / UTF-16 (LE/BE) / Shift_JIS, etc
* `Improvement` Code editor supports displaying detailed file information (path/encoding/line break format/total bytes and characters, etc.) _[`issue #395`](https://github.com/SuperMonster003/AutoJs6/issues/395)_
* `Improvement` Added operation-error prompts for intent actions (edit / view / install / send / play, etc.)
* `Improvement` webview element's url attribute supports relative paths
* `Improvement` ImageWrapper#saveTo path parameter supports relative paths
* `Improvement` images.save supports PNG file-size compression when using the quality parameter _[`issue #367`](https://github.com/SuperMonster003/AutoJs6/issues/367)_
* `Improvement` Clearing ignored update records and client-mode connection addresses is now supported
* `Improvement` Version-update information supports multi-language display (in sync with current UI language)
* `Improvement` Improved content and formatting of script exception messages in the console
* `Improvement` Sample code now supports resetting a folder to its initial contents
* `Improvement` Increased efficiency when checking APK signature information
* `Improvement` Optimized dialog display efficiency and information presentation for APK/media file type info
* `Improvement` Gradle build script now better adapts to newer versions _[`discussion #369`](https://github.com/SuperMonster003/AutoJs6/discussions/369)_
* `Dependency` Bundled Material Dialogs 0.9.6.0 (modularized)
* `Dependency` Bundled Material Date Time Picker 4.2.3 (modularized)
* `Dependency` Bundled libimagequant 2.17.0 (localized)
* `Dependency` Bundled libpng 1.6.49 (localized)
* `Dependency` Added ICU4J 77.1
* `Dependency` Added Jsoup 1.19.1
* `Dependency` Added Material Progressbar 1.4.2
* `Dependency` Added Flexmark Java HTML to Markdown 0.64.8
* `Dependency` Upgraded Gradle 8.14-rc-1 -> 8.14
* `Dependency` Upgraded AndroidX Room 2.7.0 -> 2.7.1

# v6.6.2

###### 2025/04/16

* `Feature` ui.statusBarAppearanceLight/statusBarAppearanceLightBy/navigationBarColor and related methods, for setting status bar and navigation bar styles
* `Feature` ui.statusBarHeight attribute (getter) for obtaining the status bar height _[`issue #357`](https://github.com/SuperMonster003/AutoJs6/issues/357)_
* `Feature` images.flip method for image flipping _[`issue #349`](https://github.com/SuperMonster003/AutoJs6/issues/349)_
* `Feature` Added "file extension" option in the settings page
* `Feature` Theme color settings support grouping, locating, searching, history and enhanced palette features
* `Fix` Issue where Android 15's status bar background color did not match the theme color
* `Fix` Issue where the plugins.load method failed to properly load plugins _[`issue #290`](https://github.com/SuperMonster003/AutoJs6/issues/290)_
* `Fix` Issue where the dx library could not be used properly on Android 7.x _[`issue #293`](https://github.com/SuperMonster003/AutoJs6/issues/293)_
* `Fix` Potential synchronization issues in ScriptRuntime when using require to import built-in modules (tentative fix) _[`issue #298`](https://github.com/SuperMonster003/AutoJs6/issues/298)_
* `Fix` Issue where the notice module was missing extension methods such as getBuilder _[`issue #301`](https://github.com/SuperMonster003/AutoJs6/issues/301)_
* `Fix` Issue where methods like shizuku/shell could not accept string parameters _[`issue #310`](https://github.com/SuperMonster003/AutoJs6/issues/310)_
* `Fix` Issue where the colors.pixel method could not accept single-channel image parameters _[`issue #350`](https://github.com/SuperMonster003/AutoJs6/issues/350)_
* `Fix` Issue where methods such as engines.execScript/execScriptFile had abnormal default working directories when executing scripts _[`issue #358`](https://github.com/SuperMonster003/AutoJs6/issues/358)_ _[`issue #340`](https://github.com/SuperMonster003/AutoJs6/issues/340)_ _[`issue #339`](https://github.com/SuperMonster003/AutoJs6/issues/339)_
* `Fix` Issue where floaty.window/floaty.rawWindow could not be executed on background threads
* `Fix` Issue where floaty.getClip might not correctly retrieve clipboard content _[`issue #341`](https://github.com/SuperMonster003/AutoJs6/issues/341)_
* `Fix` Issue where ui.inflate returned values were missing prototype methods such as attr/on/click
* `Fix` Issue where incorrect scope context binding when using XML syntax to use a JavaScript expression as an attribute value _[`issue #319`](https://github.com/SuperMonster003/AutoJs6/issues/319)_
* `Fix` Issue where exceptions in some method calls could not be caught by try/catch blocks _[`issue #345`](https://github.com/SuperMonster003/AutoJs6/issues/345)_
* `Fix` Issue where generating code on the layout analysis page could cause the app to crash _[`issue #288`](https://github.com/SuperMonster003/AutoJs6/issues/288)_
* `Fix` Issue where packaged applications could not properly use the shizuku module _[`issue #227`](https://github.com/SuperMonster003/AutoJs6/issues/227)_ _[`issue #231`](https://github.com/SuperMonster003/AutoJs6/issues/231)_ _[`issue #284`](https://github.com/SuperMonster003/AutoJs6/issues/284)_ _[`issue #287`](https://github.com/SuperMonster003/AutoJs6/issues/287)_ _[`issue #304`](https://github.com/SuperMonster003/AutoJs6/issues/304)_
* `Fix` Issue in the code editor where jumping to the end of a line might actually move the cursor to the beginning of the next line
* `Fix` Issue where rapid consecutive clicks on dialog-type items in the settings page could cause the app to crash
* `Improvement` Streamlined the APK file size for the packaged application template
* `Improvement` Enhanced app (and packaged apps) support for more permissions _[`issue #338`](https://github.com/SuperMonster003/AutoJs6/issues/338)_
* `Improvement` Packaging app configuration page now supports Pinyin library options
* `Improvement` Optimized the status bar background and text color on the main activity page of packaged apps
* `Improvement` Added special permission toggles (such as access all files and send notifications) to the packaged app settings page _[`issue #354`](https://github.com/SuperMonster003/AutoJs6/issues/354)_
* `Improvement` Automatically switched control text and icon colors based on the brightness of the theme color
* `Improvement` Improved visual experience when contrast between control theme color and background is too low
* `Improvement` Enhanced HEX input control in the color palette for better compatibility when pasting color values from the clipboard
* `Improvement` Set in-app navigation bar to be transparent or semi-transparent to enhance visual experience
* `Improvement` Default UI mode for status bar and navigation bar set to `md_grey_50` color in light mode
* `Improvement` Homepage drawer's accessibility service toggle now syncs with script code
* `Improvement` Homepage document page search now supports bidirectional find buttons
* `Improvement` Homepage "Files" tab now supports toggling floating button visibility via long press
* `Improvement` Code editor title text now supports auto-adjusting font size
* `Improvement` Log page floating button visibility now linked with list scrolling actions
* `Improvement` Script project configuration file project.json now supports more packaging options _[`issue #305`](https://github.com/SuperMonster003/AutoJs6/issues/305)_ _[`issue #306`](https://github.com/SuperMonster003/AutoJs6/issues/306)_
* `Improvement` Improved project.json to support lenient matching of option names and alias compatibility
* `Improvement` APK file type info dialog now includes file size and signature scheme information
* `Improvement` APK file type info dialog now supports click listeners for copying text and navigating to app details
* `Improvement` Attempted to restore com.stardust prefixed packages to improve code compatibility _[`issue #290`](https://github.com/SuperMonster003/AutoJs6/issues/290)_
* `Improvement` Enhanced floaty.window/floaty.rawWindow to support execution on both main and background threads
* `Improvement` Global getClip method now leverages floaty.getClip as needed to improve compatibility
* `Improvement` Improved compatibility when passing null paths to files.path and related methods
* `Improvement` Synchronized with the latest official upstream code of the Rhino engine and performed necessary code adaptations
* `Improvement` Enhanced README.md to better document project build and run instructions _[`issue #344`](https://github.com/SuperMonster003/AutoJs6/issues/344)_
* `Dependency` Added Eclipse Paho Client Mqtt V3 version 1.1.0 _[`issue #330`](https://github.com/SuperMonster003/AutoJs6/issues/330)_
* `Dependency` Upgraded Android SDK version from 34 to 35
* `Dependency` Upgraded Gradle from 8.12 to 8.14-rc-1
* `Dependency` Upgraded Rhino from 1.8.0-SNAPSHOT to 1.8.1-SNAPSHOT
* `Dependency` Upgraded AndroidX RecyclerView from 1.3.2 to 1.4.0
* `Dependency` Upgraded AndroidX Room from 2.6.1 to 2.7.0
* `Dependency` Upgraded AndroidX WebKit from 1.12.1 to 1.13.0
* `Dependency` Upgraded Pinyin4j from 2.5.0 to 2.5.1

# v6.6.1

###### 2025/01/01

* `Feature` Pinyin module for Chinese Pinyin conversion (Refer to project documentation > [Chinese Pinyin](https://supermonster003.github.io/AutoJs6-Documentation/#/pinyin))
* `Feature` Pinyin4j module for Chinese Pinyin conversion (Refer to project documentation > [Chinese Pinyin](https://supermonster003.github.io/AutoJs6-Documentation/#/pinyin4j))
* `Feature` Methods UiObject#isSimilar and UiObjectCollection#isSimilar for determining whether a control or a collection of controls is similar
* `Feature` Global method "currentComponent", used to obtain the name information of the currently active component
* `Fix` Issue where the project could not compile properly in certain environments due to a rollback to an earlier version
* `Fix` "Non-primitive value" exception that may occur when calling non-existent methods
* `Fix` Issue where script shortcuts could not be added properly on certain devices (tentative fix) _[`issue #221`](https://github.com/SuperMonster003/AutoJs6/issues/221)_
* `Fix` Incorrect parameter type restrictions for the automator.click/longClick methods _[`issue #275`](https://github.com/SuperMonster003/AutoJs6/issues/275)_
* `Fix` Issue where selectors did not support ConsString type parameters _[`issue #277`](https://github.com/SuperMonster003/AutoJs6/issues/277)_
* `Fix` Missing methods and properties on UiObjectCollection instances
* `Improvement` Packaging app configuration page now supports signing configuration, keystore management, and permission settings (by [luckyloogn](https://github.com/luckyloogn)) _[`pr #286`](https://github.com/SuperMonster003/AutoJs6/pull/286)_
* `Improvement` Automatically convert Simplified Chinese to Pinyin (including multi-tone characters) for generated package name suffixes when packaging single files
* `Improvement` Improved accuracy in identifying the current package name and activity name of the floating window (Priority: Shizuku > Root > A11Y)
* `Improvement` Improved accuracy in recognizing currentPackage and currentActivity (Priority: Shizuku > Root > A11Y)
* `Improvement` Restore the ability to select text content of individual entries in the log activity window via double-click or long press _[`issue #280`](https://github.com/SuperMonster003/AutoJs6/issues/280)_
* `Improvement` Recover as much critical information as possible for script projects when project.json is corrupted
* `Improvement` Support for negative arguments in the UiSelector#findOnce and UiSelector#find methods
* `Improvement` UI elements and className-related selectors now support more package name prefix omission forms (e.g., RecyclerView, Snackbar, etc.)
* `Improvement` Enhanced adaptability of app.startActivity/startDualActivity methods
* `Improvement` Synchronize with the latest upstream code of the Rhino engine and adapt it to the existing project
* `Dependency` Added Pinyin4j version 2.5.0
* `Dependency` Added Jieba Analysis version 1.0.3-SNAPSHOT (modified)
* `Dependency` Upgrade Gradle version from 8.11.1 to 8.12

# v6.6.0

###### 2024/12/02 - Built-in module rewrite, upgrade cautiously

* `Hint` The built-in modules are rewritten in Kotlin to enhance script execution efficiency, but iterative improvements are needed
* `Hint` The built-in init.js file is empty by default, allowing developers to extend built-in modules or mount external modules.
* `Feature` axios/cheerio modules, for network requests and HTML parsing (Ref to [AutoX](https://github.com/kkevsekk1/AutoX))
* `Feature` sqlite module, for SQLite database operations (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (see Project documentation > [SQLite](https://supermonster003.github.io/AutoJs6-Documentation/#/sqlite))
* `Feature` MIME module for processing and parsing MIME type strings (See project documentation > [MIME](https://supermonster003.github.io/AutoJs6-Documentation/#/mime))
* `Feature` nanoid module for string ID generation (Ref to [ai/nanoid](https://github.com/ai/nanoid))
* `Feature` Sysprops module for obtaining runtime environment configuration data (See project documentation > [System Properties](https://supermonster003.github.io/AutoJs6-Documentation/#/sysprops))
* `Feature` OCR module supports [Rapid OCR](https://github.com/RapidAI/RapidOCR) engine
* `Feature` Layout analysis supports window switching (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Feature` auto.clearCache method supports clearing control caches (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Feature` threads.pool method, for creating and using thread pools (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Feature` images.matchTemplate method supports the useTransparentMask option parameter, enabling transparent template matching (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Feature` images.requestScreenCaptureAsync method for asynchronously requesting screenshot permissions in UI mode (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Feature` images.requestScreenCapture method supports the isAsync option parameter, enabling asynchronous screen capture (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Feature` images.on('screen_capture', callback) and other event listener methods support listening for screen capture availability events (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Feature` images.stopScreenCapture method, for actively releasing resources associated with screen capture requests (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Feature` images.psnr/mse/ssim/mssim/hist/ncc and images.getSimilarity methods for obtaining image similarity metrics
* `Feature` images.isGrayscale method for determining whether an image is grayscale
* `Feature` images.invert method for negative image conversion
* `Feature` s13n.point/time methods for standardizing point objects and duration objects (See project documentation > [Normalization](https://supermonster003.github.io/AutoJs6-Documentation/#/s13n))
* `Feature` console module methods related to gravity (layout gravity), touchThrough (click-through), backgroundTint (background tinting) and other settings (See project documentation > [Console](https://supermonster003.github.io/AutoJs6-Documentation/#/console))
* `Feature` Mathx.randomInt/randomFloat methods, for obtaining random integers or floating-point numbers within a specified range
* `Feature` app.launchDual/startDualActivity methods for handling dual app launch (Requires Shizuku or Root permissions) (Experimental)
* `Feature` app.kill method for forcefully stopping an app (Requires Shizuku or Root permissions)
* `Feature` floaty.getClip method, for obtaining clipboard content by focusing a floating window
* `Fix` Memory leak in View Binding of Fragment subclasses (e.g., [DrawerFragment](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/ui/main/drawer/DrawerFragment.kt#L369) / [ExplorerFragment](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/ui/main/scripts/ExplorerFragment.kt#L48))
* `Fix` Instance memory leak in classes such as [ScreenCapture](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/core/image/capture/ScreenCapturer.java#L70) / [ThemeColorPreference](https://github.com/SuperMonster003/AutoJs6/blob/10960ddbee71f75ef80907ad5b6ab42f3e1bf31e/app/src/main/java/org/autojs/autojs/ui/settings/ThemeColorPreference.kt#L21)
* `Fix` Issue causing app crash when requesting screenshot permissions on Android 14 (by [chenguangming](https://github.com/chenguangming)) _[`pr #242`](https://github.com/SuperMonster003/AutoJs6/pull/242)_
* `Fix` Issue causing app crash when starting foreground service on Android 14
* `Fix` Issue with run button in code editor not lighting up properly on Android 14
* `Fix` FAILED ASSERTION exception in code editor debug function
* `Fix` Issue with unable to debug again properly after closing editor during code editor debug process
* `Fix` Issue with potentially omitting end characters when jumping to line end in code editor
* `Fix` App may not run properly after packaging due to missing necessary library files _[`issue #202`](https://github.com/SuperMonster003/AutoJs6/issues/202)_ _[`issue #223`](https://github.com/SuperMonster003/AutoJs6/issues/223)_ _[`pr #264`](https://github.com/SuperMonster003/AutoJs6/pull/264)_
* `Fix` Issue with packaged app unable to use opencc module properly
* `Fix` App crash when editing project due to missing specified icon resources _[`issue #203`](https://github.com/SuperMonster003/AutoJs6/issues/203)_
* `Fix` Unable to use parameters properly to obtain screenshot resources of specified screen orientation when requesting screenshot permissions
* `Fix` Issue with some devices unable to add script shortcuts properly (Trial fix) _[`issue #221`](https://github.com/SuperMonster003/AutoJs6/issues/221)_
* `Fix` Cumulative request sending delay issue with methods related to sending requests in http module _[`issue #192`](https://github.com/SuperMonster003/AutoJs6/issues/192)_
* `Fix` Shizuku service may not work properly before AutoJs6 enters the main activity page (Trial fix) _[`issue #255`](https://github.com/SuperMonster003/AutoJs6/issues/255)_
* `Fix` random(min, max) method may have out-of-bounds results
* `Fix` Issue where result type parameter of pickup methods cannot be properly passed empty arrays
* `Fix` Issue where control rectangle obtained by UiObject#bounds() may be inadvertently modified, breaking its immutability
* `Fix` Access service auto-start may encounter abnormal service issues (Trial fix)
* `Fix` Issue with text/button/input elements where text containing half-width double quotes cannot be parsed properly
* `Fix` Issue with text/textswitcher elements where autoLink attribute functionality fails
* `Fix` Issue with different scripts erroneously sharing the same ScriptRuntime object
* `Fix` Issue where the global variables HEIGHT and WIDTH lost their dynamic getter properties
* `Fix` Issue with potential high-latency startup caused by RootShell loading on script startup
* `Fix` Issue with floating console window background color setting leading to loss of rectangular rounding style
* `Fix` Issue with flickering screen when starting log activity page on main activity page
* `Fix` Issue with triggering ViewPager switch when swiping left or right on WebView control on homepage document page
* `Fix` Issue with file manager unable to recognize file extensions containing uppercase letters
* `Fix` File manager may not automatically recognize project when first entering project directory
* `Fix` Issue with file manager page unable to refresh automatically after deleting folder
* `Fix` Issue with file manager sorting files and folders where ASCII initial letter names are put back
* `Improvement` Improved tap hint experience for the "Unavailable ABI" control on the packaging app configuration page
* `Improvement` Package single file support auto-fill appropriate standardized package name and invalid character filter prompt
* `Improvement` Package single file support automatically sets icon and auto-increments version number and version name based on installed same package name application
* `Improvement` Package configuration file supports abis/libs option to specify default included ABI architecture and libraries
* `Improvement` Support relevant message prompts when abis/libs options of package configuration file are invalid or unavailable
* `Improvement` Supports using Shizuku to control 'Pointer Location' display switch
* `Improvement` Supports using Shizuku to control 'Projection Media' and 'Modify Secure Settings' permission switches
* `Improvement` automator.gestureAsync/gesturesAsync supports callback function parameters
* `Improvement` tasks module uses synchronous way for database operations to avoid potential data access inconsistencies
* `Improvement` Script execution mode supports pipeline symbol separation mode parameters (e.g., starting with `"ui|auto";`)
* `Improvement` Script execution mode supports single quotes and backticks and allows omitting semicolons (e.g., starting with `'ui';` or `'ui'`)
* `Improvement` Script execution mode supports quick import of built-in extension modules such as axios, cheerio, and dayjs (e.g., starting with `"axios";`)
* `Improvement` Script execution mode supports x or jsox mode parameters for quick enabling of JavaScript built-in object extension modules (e.g., starting with `"x";`)
* `Improvement` img element src and path attributes support local relative paths (e.g., `<img src="a.png" />`)
* `Improvement` Code editor supports intelligently determining insertion location when importing Java classes and package names
* `Improvement` images module supports using paths directly as image parameters
* `Improvement` importPackage supports string parameters
* `Improvement` In client mode, the IP address supports smart recognition when importing from the clipboard and also supports intelligent conversion of space-key input
* `Improvement` File manager supports default prefix selection when creating new files and automatically generates appropriate numeric suffix
* `Improvement` File manager specifically informs on exception message when running project _[`issue #268`](https://github.com/SuperMonster003/AutoJs6/issues/268)_
* `Improvement` File manager supports more types and displays corresponding icon symbols (supports over 800 file types)
* `Improvement` Editable file types (jpg/doc/pdf/...) in file manager have added edit buttons
* `Improvement` APK files in file manager support viewing basic information, Manifest information, and permissions list
* `Improvement` Audio/video media files in file manager support viewing basic information and MediaInfo information
* `Improvement` Excluded LeakCanary from official releases to reduce package size
* `Improvement` All English comments in project source code are accompanied by Simplified Chinese translations to enhance readability
* `Improvement` README and CHANGELOG support multi-language (Automatically generated by script)
* `Improvement` Enhance Gradle build script's version adaptability
* `Dependency` Include MIME Util version 2.3.1
* `Dependency` Include Toaster version 12.6
* `Dependency` Include EasyWindow (for Toaster) version 10.3
* `Dependency` Upgrade Gradle version from 8.5 -> 8.11.1
* `Dependency` Upgrade Rhino version 1.7.15-SNAPSHOT -> 1.8.0-SNAPSHOT
* `Dependency` Upgrade Android Material version 1.10.0 -> 1.12.0
* `Dependency` Upgrade AndroidX Annotation version 1.7.0 -> 1.9.1
* `Dependency` Upgrade AndroidX AppCompat version 1.6.1 -> 1.7.0
* `Dependency` Upgrade AndroidX WebKit version 1.8.0 -> 1.12.1
* `Dependency` Upgrade Apache Commons Lang3 version 3.13.0 -> 3.16.0
* `Dependency` Upgrade ARSCLib version 1.2.4 -> 1.3.1
* `Dependency` Upgrade Gson version 2.10.1 -> 2.11.0
* `Dependency` Upgrade Jackson DataBind version 2.13.3 -> 2.13.4.2
* `Dependency` Upgrade Joda Time version 2.12.5 -> 2.12.7
* `Dependency` Upgrade LeakCanary version 2.12 -> 2.14
* `Dependency` Upgrade MLKit Barcode Scanning version 17.2.0 -> 17.3.0
* `Dependency` Upgrade MLKit Text Recognition Chinese version 16.0.0 -> 16.0.1
* `Dependency` Upgrade Retrofit2 Converter Gson version 2.9.0 -> 2.11.0
* `Dependency` Upgrade Retrofit2 Retrofit version 2.9.0 -> 2.11.0
* `Dependency` Upgrade Desugar JDK Libs version 2.0.3 -> 2.0.4
* `Dependency` Upgrade Test Runner version 1.5.2 -> 1.6.2
* `Dependency` Upgrade JUnit Jupiter version 5.10.0 -> 5.10.3
* `Dependency` Downgrade OkHttp3 version 5.0.0-alpha.11 -> 4.12.0

# v6.5.0

###### 2023/12/02

* `Feature` opencc module, for conversion between Simplified and Traditional Chinese and regional vocabulary (see Project documentation > [Chinese conversion](https://supermonster003.github.io/AutoJs6-Documentation/#/opencc)) (Ref to [LZX284](https://github.com/SuperMonster003/AutoJs6/pull/187/files#diff-8cff73265af19c059547b76aca8882cbaa3209291406f52df1dafbbc78e80c46R268))
* `Feature` UiSelector adds [plus](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType?id=m-plus) and [append](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType?id=m-append) methods _[`issue #115`](https://github.com/SuperMonster003/AutoJs6/issues/115)_
* `Feature` Packaging app configuration page now supports filtering for ABI and libraries (Ref to [AutoX](https://github.com/kkevsekk1/AutoX)) _[`issue #189`](https://github.com/SuperMonster003/AutoJs6/issues/189)_
* `Fix` Abnormally large file size issue in packaged applications (Ref to [AutoX](https://github.com/kkevsekk1/AutoX) / [LZX284](https://github.com/SuperMonster003/AutoJs6/pull/187/files#diff-d932ac49867d4610f8eeb21b59306e8e923d016cbca192b254caebd829198856R61)) _[`issue #176`](https://github.com/SuperMonster003/AutoJs6/issues/176)_
* `Fix` Issue where packaged applications cannot display and print some exception messages
* `Fix` Fixed an issue where a blank app icon could appear after selecting an app icon on the packaging app configuration page
* `Fix` Issue where packaged apps including the ML Kit OCR library could encounter a context-not-initialized exception
* `Fix` ocr.recognizeText/detect methods not working
* `Fix` Mismatch between displayed language and application setting language for some texts (such as log page)
* `Fix` Text overflow issue in home page drawer switch items for some languages
* `Fix` Issue where accessibility service automatically closes immediately after being enabled on some devices without any prompt messages _[`issue #181`](https://github.com/SuperMonster003/AutoJs6/issues/181)_
* `Fix` Issue where enabling accessibility service on some devices might cause application crash due to physical keys (attempted fix) _[`issue #183`](https://github.com/SuperMonster003/AutoJs6/issues/183)_ _[`issue #186`](https://github.com/SuperMonster003/AutoJs6/issues/186#issuecomment-1817307790)_
* `Fix` Issue with pickup functionality after restarting accessibility service using auto(true) (attempted fix) _[`issue #184`](https://github.com/SuperMonster003/AutoJs6/issues/184)_
* `Fix` Issue where accessibility service cannot be used on Android 7.x
* `Fix` Issue where creating floating window in floaty module might cause application crash when dragging (attempted fix)
* `Fix` Issue where app.startActivity cannot use shorthand parameters _[`issue #182`](https://github.com/SuperMonster003/AutoJs6/issues/182)_ _[`issue #188`](https://github.com/SuperMonster003/AutoJs6/issues/188)_
* `Fix` Issue where code throws exception when imported class name conflicts with global variable using importClass _[`issue #185`](https://github.com/SuperMonster003/AutoJs6/issues/185)_
* `Fix` Issue where runtime.loadJar/loadDex methods might not work properly on Android 14 (attempted fix)
* `Fix` Issue where 'Layout Bounds Analysis' and 'Layout Hierarchy Analysis' are unavailable in Android system quick settings panel _[`issue #193`](https://github.com/SuperMonster003/AutoJs6/issues/193)_
* `Fix` Issue where auto-update check might cause application [ANR](https://developer.android.com/topic/performance/vitals/anr) (attempted fix) _[`issue #186`](https://github.com/SuperMonster003/AutoJs6/issues/186)_
* `Fix` Issue where file manager cannot return to workspace path page after clicking 'Up' button in example code folder _[`issue #129`](https://github.com/SuperMonster003/AutoJs6/issues/129)_
* `Fix` Issue where replace button is not shown when using replace function in code editor
* `Fix` Issue where long-press delete in code editor might cause application crash (attempted fix)
* `Fix` Issue where fx button in code editor cannot show module function quick panel
* `Fix` Issue where module function quick panel button function name might overflow in code editor
* `Improvement` The code editor module's quick function panel adapts to night mode
* `Improvement` The startup page of the packaged application is adapted to night mode, and the layout of application icons is adjusted
* `Improvement` Packaging app configuration page now supports using the soft keyboard ENTER key to move the cursor focus
* `Improvement` Packaging app configuration page now supports tapping ABI headings and library headings to toggle select-all state
* `Improvement` Packaging app configuration page now uses smarter default ABI selection and adds guidance hints for unavailable options
* `Improvement` The file manager's folder right-click menu adds a packaging application option
* `Improvement` The file manager adjusts the display of menu items based on the type and characteristics of files and folders
* `Improvement` When accessibility services are enabled but malfunction, an abnormal state is reflected in the drawer switch of the AutoJs6 homepage
* `Improvement` The console includes detailed stack information when printing error messages.
* `Dependency` Added ARSCLib version 1.2.4
* `Dependency` Added Flexbox version 3.0.0
* `Dependency` Added Android OpenCC version 1.2.0
* `Dependency` Upgrade Gradle version from 8.5-rc-1 -> 8.5

# v6.4.2

###### 2023/11/15

* `Feature` dialogs.build method supports the inputSingleLine option parameter
* `Feature` console.setTouchable method, for setting whether the floating console window accepts touch input _[`issue #122`](https://github.com/SuperMonster003/AutoJs6/issues/122)_
* `Fix` Issue where some methods in ocr module could not recognize region parameters _[`issue #162`](https://github.com/SuperMonster003/AutoJs6/issues/162)_ _[`issue #175`](https://github.com/SuperMonster003/AutoJs6/issues/175)_
* `Fix` Issue where version details could not be retrieved when a new version is found on Android 7.x
* `Fix` Issue where requesting screenshot permission on Android 14 caused application crash
* `Fix` Issue where quickly switching 'Floating Button' switch on the home page drawer might cause application crash
* `Fix` Issue where floating button might still be displayed after rebooting the application when it was closed using menu
* `Fix` Issue where changing AutoJs6 language in settings page could not take effect on systems Android 13 and above
* `Fix` Issue where initial build could not automatically complete OpenCV resource deployment using build tools
* `Improvement` Native implementation of bridges module to improve script execution efficiency (Ref to [aiselp](https://github.com/aiselp/AutoX/commit/7c41af6d2b9b36d00440a9c8b7e971d025f98327))
* `Improvement` Refactored accessibility service related code to enhance stability of accessibility service functionality (experimental) _[`issue #167`](https://github.com/SuperMonster003/AutoJs6/issues/167)_
* `Improvement` Enhanced print output format for UiObject and UiObjectCollection
* `Improvement` Added upgrade prompt when Gradle JDK version does not meet the requirements in build tools
* `Dependency` Upgraded Gradle version from 8.4 -> 8.5-rc-1
* `Dependency` Downgraded Commons IO version from 2.14.0 -> 2.8.0
* `Dependency` Downgraded Jackson DataBind version from 2.14.3 -> 2.13.3

# v6.4.1

###### 2023/11/02

* `Fix` Issue where build tools could not adapt to unknown platforms (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #158`](https://github.com/SuperMonster003/AutoJs6/pull/158)_
* `Fix` Issue where script exit might cause application crash _[`issue #159`](https://github.com/SuperMonster003/AutoJs6/issues/159)_
* `Fix` Incorrect return value type for body.contentType in http module's response object _[`issue #142`](https://github.com/SuperMonster003/AutoJs6/issues/142)_
* `Fix` Incorrect return data for device.width and device.height _[`issue #160`](https://github.com/SuperMonster003/AutoJs6/issues/160)_
* `Fix` Issue where long-press delete in code editor might cause application crash (attempted fix) _[`issue #156`](https://github.com/SuperMonster003/AutoJs6/issues/156)_
* `Fix` Issue where reverse selecting text in code editor followed by normal operations might cause application crash
* `Fix` Issue where long-pressing AutoJs6 application icon on some devices could not display shortcut menu
* `Fix` Issue where clicking confirm button was unresponsive when packaging project on some devices
* `Fix` Issue where app.sendBroadcast and app.startActivity could not use shorthand parameters
* `Fix` Functional anomaly when calling methods like JsWindow#setPosition in floaty module for the first time
* `Improvement` Added Termux related permissions to support Intent calls to Termux for executing ADB commands _[`issue #136`](https://github.com/SuperMonster003/AutoJs6/issues/136)_
* `Improvement` http module's response object can reuse body.string and body.bytes() methods
* `Improvement` Added GitHub Actions support for automatic packaging (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #158`](https://github.com/SuperMonster003/AutoJs6/pull/158)_
* `Improvement` Build tools adapt to Temurin platform
* `Dependency` Upgraded Gradle version from 8.4-rc-3 -> 8.4
* `Dependency` Upgraded Android dx version from 1.11 -> 1.14

# v6.4.0

###### 2023/10/30

* `Feature` ocr module supports Paddle Lite engine (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #120`](https://github.com/SuperMonster003/AutoJs6/pull/120)_
* `Feature` Packaging function supports internal and external plugin packaging methods (by [LZX284](https://github.com/LZX284)) _[`pr #151`](https://github.com/SuperMonster003/AutoJs6/pull/151)_
* `Feature` WebSocket module, for WebSocket communication (see Project documentation > [WebSocket](https://supermonster003.github.io/AutoJs6-Documentation/#/webSocketType))
* `Feature` barcode/qrcode modules, for barcode and QR code recognition (see Project documentation > [Barcode](https://supermonster003.github.io/AutoJs6-Documentation/#/barcode) / [QR code](https://supermonster003.github.io/AutoJs6-Documentation/#/qrcode))
* `Feature` shizuku module (Refer to project documentation > [Shizuku](https://supermonster003.github.io/AutoJs6-Documentation/#/shizuku)) and permission switch in home page drawer
* `Feature` device.rotation/orientation and related properties, for obtaining screen orientation
* `Feature` Support for static property access of internal Java classes
* `Feature` Support for selecting and switching application language in Android system settings page (Android 13 and above)
* `Feature` [App shortcuts](https://developer.android.com/guide/topics/ui/shortcuts?hl=zh-cn), added through Settings or activated by long-pressing the app icon, for opening documentation, settings and other pages
* `Fix` Re-merged some PRs (by [aiselp](https://github.com/aiselp)) to solve the issue where some scripts could not end normally _[`pr #75`](https://github.com/SuperMonster003/AutoJs6/pull/75)_ _[`pr #78`](https://github.com/SuperMonster003/AutoJs6/pull/78)_
* `Fix` Issue where packaged applications could not use new APIs in AutoJs6 (by [LZX284](https://github.com/LZX284)) _[`pr #151`](https://github.com/SuperMonster003/AutoJs6/pull/151)_ _[`issue #149`](https://github.com/SuperMonster003/AutoJs6/issues/149)_
* `Fix` Styling anomaly in packaged applications under system night mode
* `Fix` Issue where file extension information was lost when saving files locally with VSCode plugin
* `Fix` Issue where running project with coroutine feature caused uncaught exceptions leading to application crash
* `Fix` Issue where floating button could not record its position state information when restarting or exiting application
* `Fix` Issue where floating button might overflow the screen when screen rotated to landscape orientation _[`issue #90`](https://github.com/SuperMonster003/AutoJs6/issues/90)_
* `Fix` Issue where floating button's coordinates and screen edge directions could not be restored when screen rotated multiple times
* `Fix` Issue where updated device configuration information could not be retrieved when device screen orientation changed _[`issue #153`](https://github.com/SuperMonster003/AutoJs6/issues/153)_
* `Fix` Issue where Toolbar title font size was too small when screen rotated to landscape orientation
* `Fix` Issue where home page tabs layout was too crowded when screen rotated to landscape orientation
* `Fix` Issue where message floating frame might miss or repeatedly display in some devices
* `Fix` Issue where message floating frame might be obstructed when multiple scripts are running simultaneously _[`issue #67`](https://github.com/SuperMonster003/AutoJs6/issues/67)_
* `Fix` Issue where clicking layout while analyzing layout with broadcast could not pop up menu and caused application crash
* `Fix` Issue where WebSocket instances created from the second time onwards could not normally trigger listeners
* `Fix` Reverted importPackage's global redirection method to avoid package import anomalies in some scopes _[`issue #88`](https://github.com/SuperMonster003/AutoJs6/issues/88)_
* `Fix` Issue where using copy or export functions in log activity page might cause application crash
* `Improvement` Renamed export function to send function and re-implemented meaningful export function in log activity page
* `Improvement` The log page send function automatically truncates an excessive number of entries and displays a notice
* `Improvement` ocr module is compatible with both ML Kit and Paddle Lite engines (Refer to project documentation > [Optical Character Recognition](https://supermonster003.github.io/AutoJs6-Documentation/#/ocr?id=p-mode))
* `Improvement` Increased the success rate of auto-starting accessibility service
* `Improvement` Migrated Kotlin annotation processor from kapt to KSP
* `Improvement` Build tools support IntelliJ IDEA EAP versions
* `Improvement` Build tools adapt to Java release versions as much as possible to avoid 'invalid release version' issues
* `Improvement` Build tools optimize IDE and related plugin downgrade logic and add version prediction capability
* `Improvement` Adapted to VSCode plugin 1.0.7
* `Dependency` Added Rikka Shizuku version 13.1.5
* `Dependency` Added MLKit Barcode Scanning version 17.2.0
* `Dependency` Upgraded Android SDK version from 33 -> 34
* `Dependency` Upgraded OpenCV version from 4.5.5 -> 4.8.0 (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `Dependency` Upgraded Gradle version from 8.3-rc-1 -> 8.4-rc-3
* `Dependency` Upgraded Apache Commons Lang3 version from 3.12.0 -> 3.13.0
* `Dependency` Upgraded Glide version from 4.15.1 -> 4.16.0
* `Dependency` Upgraded Android Analytics version from 14.3.0 -> 14.4.0
* `Dependency` Upgraded AndroidX WebKit version from 1.7.0 -> 1.8.0
* `Dependency` Upgraded AndroidX Preference version from 1.2.0 -> 1.2.1
* `Dependency` Upgraded AndroidX Annotation version from 1.6.0 -> 1.7.0
* `Dependency` Upgraded AndroidX RecyclerView version from 1.3.0 -> 1.3.2
* `Dependency` Upgraded Android Material version from 1.9.0 -> 1.10.0
* `Dependency` Upgraded AndroidX AppCompat version from 1.4.2 -> 1.6.1
* `Dependency` Upgraded Commons IO version from 2.8.0 -> 2.14.0
* `Dependency` Upgraded Jackson DataBind version from 2.13.3 -> 2.14.3
* `Dependency` Removed Zeugma Solutions LocaleHelper version 1.5.1

# v6.3.3

###### 2023/07/21

* `Feature` Code commenting feature in code editor (by [little-alei](https://github.com/little-alei)) _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_
* `Feature` auto.stateListener property, for listening to accessibility service connection state (by [little-alei](https://github.com/little-alei)) _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_
* `Feature` UiObject#nextSibling/lastChild/offset and related methods, for widget navigation (see Project documentation > [Widget nodes](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType))
* `Fix` Issue where VSCode plugin could not parse data when script character total length exceeded four-decimal digits _[`issue #91`](https://github.com/SuperMonster003/AutoJs6/issues/91)_ _[`issue #93`](https://github.com/SuperMonster003/AutoJs6/issues/93)_ _[`issue #100`](https://github.com/SuperMonster003/AutoJs6/issues/100)_ _[`issue #109`](https://github.com/SuperMonster003/AutoJs6/issues/109)_
* `Fix` Issue where VSCode plugin could not save file properly _[`issue #92`](https://github.com/SuperMonster003/AutoJs6/issues/92)_ _[`issue #94`](https://github.com/SuperMonster003/AutoJs6/issues/94)_
* `Fix` Issue where clicking 'Manage Accessibility Service' in floating button menu might not trigger page navigation
* `Fix` Issue where runtime.requestPermissions method was missing _[`issue #104`](https://github.com/SuperMonster003/AutoJs6/issues/104)_
* `Fix` Issue where events.emitter did not support MainThreadProxy parameter _[`issue #103`](https://github.com/SuperMonster003/AutoJs6/issues/103)_
* `Fix` Code formatting issue in code editor present in _[`pr #78`](https://github.com/SuperMonster003/AutoJs6/pull/78)_
* `Fix` StackOverflow error issue in ClassLoader call stack when using JavaAdapter _[`issue #99`](https://github.com/SuperMonster003/AutoJs6/issues/99)_ _[`issue #110`](https://github.com/SuperMonster003/AutoJs6/issues/110)_
* `Improvement` Adjusted module scope (by [aiselp](https://github.com/aiselp)) _[`pr #75`](https://github.com/SuperMonster003/AutoJs6/pull/75)_ _[`pr #78`](https://github.com/SuperMonster003/AutoJs6/pull/78)_
* `Improvement` Removed signature verification during launch for release version apps (by [LZX284](https://github.com/LZX284)) _[`pr #81`](https://github.com/SuperMonster003/AutoJs6/pull/81)_
* `Improvement` Enhanced editor code commenting behavior, style, and cursor position handling based on _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_
* `Improvement` Added code commenting menu item based on _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_
* `Improvement` Adapted to VSCode plugin 1.0.6
* `Improvement` Added level parameter support to UiObject#parent method (Refer to project documentation > [UiObject](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType))
* `Dependency` Upgraded Gradle version from 8.2 -> 8.3-rc-1

# v6.3.2

###### 2023/07/06

* `Feature` crypto module, for data encryption and decryption (see Project documentation > [Crypto](https://supermonster003.github.io/AutoJs6-Documentation/#/crypto)) _[`issue #70`](https://github.com/SuperMonster003/AutoJs6/issues/70)_
* `Feature` Added textswitcher / viewswitcher / viewflipper / numberpicker / video / search controls to UI mode
* `Feature` Added copy and export log functionalities to Log Activity Page _[`issue #76`](https://github.com/SuperMonster003/AutoJs6/issues/76)_
* `Feature` Added IP address history feature to Client Mode
* `Fix` Issue where IP address information might not be displayed after auto-connecting in Client Mode or auto-starting in Server Mode
* `Fix` Issue where connection is lost and cannot be reconnected after switching language or night mode in Client Mode and Server Mode
* `Fix` Issue where custom port could not be used when entering target address in Client Mode
* `Fix` Issue where some characters cause AutoJs6 to crash when entering target address in Client Mode
* `Fix` Issue where remote commands in VSCode plugin might fail to parse, causing commands to be unresponsive (tentative fix)
* `Fix` Issue where version details could not be fetched when a new version is discovered on Android 7.x
* `Fix` Issue where images.pixel could not get pixel color values from accessibility service screenshots _[`issue #73`](https://github.com/SuperMonster003/AutoJs6/issues/73)_
* `Fix` Issue where built-in properties could not be used with Android native controls (uppercase) in UI mode
* `Fix` Issue where runtime.loadDex/loadJar only the first file took effect when loading multiple files _[`issue #88`](https://github.com/SuperMonster003/AutoJs6/issues/88)_
* `Fix` Issue where launcher only displayed document icon when installing app on some devices (tentative fix) _[`issue #85`](https://github.com/SuperMonster003/AutoJs6/issues/85)_
* `Improvement` Adapted to VSCode plugin 1.0.5
* `Improvement` Display target IP address in home page drawer subtitle during Client Mode connection
* `Improvement` Added prompt for invalid input when entering target address in Client Mode
* `Improvement` Supported using enter key on soft keyboard to establish connection in Client Mode
* `Improvement` Kept Server Mode active after being enabled (unless manually closed or app process ended) _[`issue #64`](https://github.com/SuperMonster003/AutoJs6/issues/64#issuecomment-1596990158)_
* `Improvement` Implemented bidirectional version detection and prompt abnormal results between AutoJs6 and VSCode plugin _[`issue #89`](https://github.com/SuperMonster003/AutoJs6/issues/89)_
* `Improvement` Supported cheerio module (Ref to [aiselp](https://github.com/aiselp/AutoX/commit/7176f5ad52d6904383024fb700bf19af75e22903)) _[`issue #65`](https://github.com/SuperMonster003/AutoJs6/issues/65)_
* `Improvement` JsWebSocket instance supports rebuild method to recreate instance and establish connection _[`issue #69`](https://github.com/SuperMonster003/AutoJs6/issues/69)_
* `Improvement` base64 module supports number array and Java byte array as main parameters for encoding and decoding
* `Improvement` Added support for JavaMail for Android _[`issue #71`](https://github.com/SuperMonster003/AutoJs6/issues/71)_
* `Improvement` Used Blob data type when fetching version update information to enhance adaptability in proxy-free network environments
* `Improvement` Added reading SMS data permission (android.permission.READ_SMS) (default off)
* `Improvement` Internal implementation of findMultiColors method (by [LYS86](https://github.com/LYS86)) _[`pr #72`](https://github.com/SuperMonster003/AutoJs6/pull/72)_
* `Improvement` Supported loading by directory level or simultaneously loading multiple files with runtime.loadDex/loadJar/load
* `Dependency` Upgraded LeakCanary version from 2.11 -> 2.12
* `Dependency` Upgraded Android Analytics version from 14.2.0 -> 14.3.0
* `Dependency` Upgraded Gradle version from 8.2-milestone-1 -> 8.2

# v6.3.1

###### 2023/05/26

* `Feature` Release notification permission and home page drawer switch _[`issue #55`](https://github.com/SuperMonster003/AutoJs6/issues/55)_
* `Feature` UI mode supports simple Android layout parsing (Refer to Sample Code > Layout > Simple Android Layout)
* `Feature` Added console / imagebutton / ratingbar / switch / textclock / togglebutton controls to UI mode
* `Feature` UI mode supports [OmniColor](https://supermonster003.github.io/AutoJs6-Documentation/#/omniTypes?id=omnicolor) type for control color values (e.g., color="orange")
* `Feature` Fully supports attr method for control properties in UI mode (e.g., ui.text.attr('color', 'blue'))
* `Feature` Supports concise form for boolean type property values in UI mode (e.g., clickable="true" can be shortened to clickable or isClickable)
* `Feature` Button control supports isColored and isBorderless boolean properties
* `Feature` console.resetGlobalLogConfig method for resetting global log configuration
* `Feature` web.newWebSocket method for creating WebSocket instance (Refer to project documentation > [Web](https://supermonster003.github.io/AutoJs6-Documentation/#/web?id=m-newwebsocket))
* `Fix` Abnormal folder sorting in File Manager
* `Fix` Issue where floaty module built floating window could not adjust style and position _[`issue #60`](https://github.com/SuperMonster003/AutoJs6/issues/60)_
* `Fix` Issue where floaty module built floating window overlapped with system status bar
* `Fix` Functional anomaly in http.postMultipart method _[`issue #56`](https://github.com/SuperMonster003/AutoJs6/issues/56)_
* `Fix` Issue where scripts could not run on Android 7.x _[`issue #61`](https://github.com/SuperMonster003/AutoJs6/issues/61)_
* `Fix` Issue where project could not be built when sign.property file was missing
* `Fix` Issue where AutoJs6 might crash when placed in the background due to lack of foreground notification permission in higher versions (API >= 33)
* `Fix` Issue where floating button in log window could not clear logs after invoking console.show method
* `Fix` NullPointerException related to prototype during script debugging in script editor
* `Fix` Issue where script editor ran temporary scripts in cache folder instead of saving and running at original location, to prevent potential loss of script content
* `Fix` Adjusted level color bar width in layout analysis to avoid control names not displaying when there are too many levels _[`issue #46`](https://github.com/SuperMonster003/AutoJs6/issues/46)_
* `Improvement` Added exit button to close window in layout analysis floating window _[`issue #63`](https://github.com/SuperMonster003/AutoJs6/issues/63)_
* `Improvement` Used abbreviated form for absolute script paths to reduce text length and increase readability
* `Improvement` Replaced use of Error with Exception to avoid crashing AutoJs6 on exceptions
* `Improvement` Migrated view binding method from ButterKnife to View Binding _[`issue #48`](https://github.com/SuperMonster003/AutoJs6/issues/48)_
* `Improvement` Auto-started Server Mode on AutoJs6 launch when it was abnormally closed _[`issue #64`](https://github.com/SuperMonster003/AutoJs6/issues/64)_
* `Improvement` Auto-reconnected last used address in Client Mode on AutoJs6 launch when it was abnormally closed
* `Dependency` Upgraded LeakCanary version from 2.10 -> 2.11
* `Dependency` Upgraded Android Material version from 1.8.0 -> 1.9.0
* `Dependency` Upgraded AndroidX WebKit version from 1.6.1 -> 1.7.0
* `Dependency` Upgraded OkHttp3 version from 3.10.0 -> 5.0.0-alpha.9 -> 5.0.0-alpha.11
* `Dependency` Upgraded MLKit Text Recognition Chinese version from 16.0.0-beta6 -> 16.0.0

# v6.3.0

###### 2023/04/29

* `Feature` ocr module, for optical character recognition (see Project documentation > [Optical character recognition](https://supermonster003.github.io/AutoJs6-Documentation/#/ocr)) _[`issue #8`](https://github.com/SuperMonster003/AutoJs6/issues/8)_
* `Feature` notice module, for sending notifications (see Project documentation > [Notifications](https://supermonster003.github.io/AutoJs6-Documentation/#/notice))
* `Feature` s13n module, for data standardization (see Project documentation > [Standardization](https://supermonster003.github.io/AutoJs6-Documentation/#/s13n))
* `Feature` Color class, for creating and manipulating color objects (see Project documentation > [Color class](https://supermonster003.github.io/AutoJs6-Documentation/#/colorType))
* `Feature` colors.setPaintColor method, for setting android.graphics.Paint colors (see Project documentation > [Colors](https://supermonster003.github.io/AutoJs6-Documentation/#/color?id=m-setpaintcolor))
* `Feature` Keep the screen on functionality and setting options while in the foreground
* `Feature` Independent documentation launcher, for reading app documentation (can be hidden or shown in Settings)
* `Fix` Abnormal function of colors.toString method
* `Fix` Color constants assignment error in colors.material color space
* `Fix` Abnormal function of app.openUrl method automatically adding protocol prefix
* `Fix` Abnormal behavior of app.viewFile/editFile when the parameter corresponding file does not exist
* `Fix` Callback function of pickup method cannot be called
* `Fix` Selectors bounds/boundsInside/boundsContains cannot normally filter narrow empty rectangles (e.g., inverted boundary rectangles) _[`issue #49`](https://github.com/SuperMonster003/AutoJs6/issues/49)_
* `Fix` Higher probability of accessibility services encountering service exceptions (tentative fix)
* `Fix` The bounds attribute value of control information displayed by layout analysis is replaced by a comma symbol
* `Fix` Issue causing app crash when clicking or long pressing the home document tab after changing theme or language
* `Fix` Text editor jitter issue when zooming font size with two fingers
* `Fix` Issue with some dependency sources unable to be downloaded in build scripts (now fully integrated) _[`issue #40`](https://github.com/SuperMonster003/AutoJs6/issues/40)_
* `Fix` Issue with Tasker unable to add AutoJs6 Action Plugin (tentative fix) _[`issue #41`](https://github.com/SuperMonster003/AutoJs6/issues/41)_
* `Fix` Issue with ButterKnife annotations unable to parse resource ID when compiling projects with higher version JDKs _[`issue #48`](https://github.com/SuperMonster003/AutoJs6/issues/48)_
* `Fix` Issue with images.medianBlur size parameter usage not matching documentation
* `Fix` Issue with engines module losing the period symbol between file name and extension when displaying full script name
* `Fix` Potential computational error in the weighted RGB distance detection algorithm internal implementation (tentative fix)
* `Fix` Issue with console module floating window related methods not usable before the show method
* `Fix` Issue with console.setSize and other methods possibly not taking effect _[`issue #50`](https://github.com/SuperMonster003/AutoJs6/issues/50)_
* `Fix` Issue with UI mode date picker minDate and maxDate attributes unable to correctly parse date format
* `Fix` Issue with switching to the home "Task" tab page quickly after running the script displaying two identical running tasks
* `Fix` Issue with file management page state possibly being reset when returning from other pages _[`issue #52`](https://github.com/SuperMonster003/AutoJs6/issues/52)_
* `Fix` Issue with file management page sort state not matching icon display state
* `Improvement` Added file and folder modification time display on the file management page
* `Improvement` File management page sort type supports status memory
* `Improvement` README.md added sections for project build and script development assistance _[`issue #33`](https://github.com/SuperMonster003/AutoJs6/issues/33)_
* `Improvement` Support active downgrade (fallback) of JDK version in Gradle build script
* `Improvement` Support for Gradle build script to automatically select appropriate build tool versions based on platform type and version (to some extent)
* `Improvement` Region option parameter of images module related methods supports more input methods (refer to project documentation > [Omni Types](https://supermonster003.github.io/AutoJs6-Documentation/#/omniTypes?id=omniregion))
* `Improvement` Added pref/homepage/docs/about etc. support for shorthand parameters in app.startActivity
* `Improvement` Mounted global methods of web module to the module itself to enhance availability (refer to project documentation > [World Wide Web](https://supermonster003.github.io/AutoJs6-Documentation/#/web))
* `Improvement` Default implementation of some commonly used WebView setting options in web.newInjectableWebView method
* `Improvement` Added various conversion methods, utility methods, more static constants and color names that can be directly used as parameters in colors module
* `Improvement` Added various console floating window style configuration methods in console module and support for unified window style configuration by build builder
* `Improvement` Support dragging title area to move window position for console floating window
* `Improvement` Support automatic delayed closing after script ends for console floating window
* `Improvement` Support adjusting font size with pinch-to-zoom for both console floating window and its Activity window
* `Improvement` Support timeout option parameter for http module related methods
* `Dependency` Localized Auto.js APK Builder version 1.0.3
* `Dependency` Localized MultiLevelListView version 1.1
* `Dependency` Localized Settings Compat version 1.1.5
* `Dependency` Localized Enhanced Floaty version 0.31
* `Dependency` Added MLKit Text Recognition Chinese version 16.0.0-beta6
* `Dependency` Upgraded Gradle version 8.0-rc-1 -> 8.2-milestone-1
* `Dependency` Upgraded Android Material version 1.7.0 -> 1.8.0
* `Dependency` Upgraded Glide version 4.14.2 -> 4.15.1
* `Dependency` Upgraded Joda Time version 2.12.2 -> 2.12.5
* `Dependency` Upgraded Android Analytics version 14.0.0 -> 14.2.0
* `Dependency` Upgraded AndroidX WebKit version 1.5.0 -> 1.6.1
* `Dependency` Upgraded AndroidX RecyclerView version 1.2.1 -> 1.3.0
* `Dependency` Upgraded Zip4j version 2.11.2 -> 2.11.5
* `Dependency` Upgraded JUnit Jupiter version 5.9.2 -> 5.9.3
* `Dependency` Upgraded AndroidX Annotation version 1.5.0 -> 1.6.0
* `Dependency` Upgraded Jackson DataBind version 2.14.1 -> 2.14.2
* `Dependency` Upgraded Desugar JDK Libs version 2.0.0 -> 2.0.3

# v6.2.0

###### 2023/01/21

* `Feature` Redesign and rewrite of project documentation (partially completed)
* `Feature` Multilingual support for Spanish/French/Russian/Arabic/Japanese/Korean/English/Traditional Chinese and other languages
* `Feature` Added path selection/history/default value intelligent suggestion functions to the work path setting options
* `Feature` File manager supports jumping to the parent directory of any directory (up to "Internal Storage")
* `Feature` File manager supports setting any directory as the work path shortcut
* `Feature` Ignoring version updates and managing ignored update records
* `Feature` Text editor supports zooming font size with two fingers
* `Feature` UiSelector#idHex selector, for filtering widgets by hexadecimal IDs (see Project documentation > [Selectors](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType))
* `Feature` UiSelector#action selector, for filtering widgets by supported actions (see Project documentation > [Selectors](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType))
* `Feature` Match selectors such as UiSelector#xxxMatch, for regular expression matching (see Project documentation > [Selectors](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType))
* `Feature` UiSelector#pickup selector, for obtaining widgets using combined conditions (see Project documentation > [Selectors](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType)) _[`issue #22`](https://github.com/SuperMonster003/AutoJs6/issues/22)_
* `Feature` UiObject#detect method, for widget detection (see Project documentation > [Widget nodes](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType))
* `Feature` UiObject#compass method, for widget navigation (see Project documentation > [Widget nodes](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType)) _[`issue #23`](https://github.com/SuperMonster003/AutoJs6/issues/23)_
* `Feature` wait global method, for conditional waiting (see Project documentation > [Global object](https://supermonster003.github.io/AutoJs6-Documentation/#/global?id=m-wait))
* `Feature` cX/cY/cYx global methods, for coordinate scaling (see Project documentation > [Global object](https://supermonster003.github.io/AutoJs6-Documentation/#/global?id=m-cx))
* `Feature` App global type, for enumerating applications (see Project documentation > [App enumeration class](https://supermonster003.github.io/AutoJs6-Documentation/#/appType))
* `Feature` i18n module, for JavaScript multilingual processing (based on banana-i18n) (see Project documentation > Internationalization)
* `Fix` Page text flickering and some page button function anomalies after software language switching
* `Fix` Issue with project toolbar not displaying after software startup when work path is a project
* `Fix` Issue with work path possibly changing automatically following software language switching _[`issue #19`](https://github.com/SuperMonster003/AutoJs6/issues/19)_
* `Fix` Significant delay in scheduled task startup (tentative fix) _[`issue #21`](https://github.com/SuperMonster003/AutoJs6/issues/21)_
* `Fix` Issue with internal modules with dependencies unable to be used normally when JavaScript module name is overwritten _[`issue #29`](https://github.com/SuperMonster003/AutoJs6/issues/29)_
* `Fix` Issue with Android higher versions possibly not automatically collapsing the quick settings panel after clicking relevant icons (tentative fix) _[`issue #7`](https://github.com/SuperMonster003/AutoJs6/issues/7)_
* `Fix` Issue with overlapping of some pages and notification bar area on higher version Andes systems
* `Fix` Issue with example code setting brush color not running normally on Android 10 and above
* `Fix` Corrected example code "Music Manager" to "File Manager" and restored normal function
* `Fix` Issue with possible localization drift when refreshing file manager
* `Fix` Issue with binding error in ui module scope causing some UI-based scripts to not access component properties
* `Fix` Issue with losing recorded content due to external area click in the dialog box when entering file name after recording script
* `Fix` Issue with automatic line-wrapping failure causing content loss when some chapter titles in the document exceed screen width
* `Fix` Issue with example code area in the document unable to slide left and right normally
* `Fix` Issue with abnormal performance and inability to undo refresh operation when refreshing document page
* `Fix` Issue with night mode linkage failure of home drawer after initial installation
* `Fix` Issue with night mode forced on after application startup when system night mode is on
* `Fix` Issue with theme color possibly not taking effect after night mode is turned on
* `Fix` Issue with some setting options text and background color being the same and unrecognizable in night mode
* `Fix` Issue with navigation bar buttons hard to identify on Android 7.x system when night mode is off
* `Fix` Issue with incomplete display of function button text on the about page due to excessive text length
* `Fix` Issue with text and button overlap on the home drawer settings item title due to excessive length
* `Fix` Issue with root permission switch status not synchronized after prompt message dialog disappears on home drawer permission
* `Fix` Issue with no ADB tool dialog popping up when root permission fails to modify home drawer permission switches
* `Fix` Issue with no root permission prompt during initial use of pointer position display
* `Fix` Abnormal layout of icon elements on the icon selection page
* `Fix` Issue with screen flickering caused by night mode setting when starting the text editor (tentative fix)
* `Fix` Issue with the maximum available value limited when setting font size in text editor
* `Fix` Issue with runtime duration not being logged in the log after script execution ends in some Android systems
* `Fix` Issue with floating button still displayed after application restart when floating button menu close button was used
* `Fix` Issue with menu overflow below long press list item possibly causing pop-up menu overflow screen during layout hierarchy analysis
* `Fix` Possible issue with request not closing in http.post and other methods
* `Fix` Issue with loss of alpha channel information in the result when colors.toString method alpha channel is 0
* `Improvement` Redirected public classes of Auto.js 4.x version to achieve downward compatibility as far as possible (to some extent)
* `Improvement` Merged all project modules to avoid possible circular references and other issues (temporarily removed inrt module)
* `Improvement` Migrated Gradle build configuration from Groovy to KTS
* `Improvement` Added multi-language support to Rhino exception messages
* `Improvement` Home drawer permission switch prompts message only when enabled
* `Improvement` Home drawer layout closely aligned under the status bar to avoid the top color strip's low compatibility
* `Improvement` Displayed IP address of corresponding device in home drawer after client and server establish a connection
* `Improvement` Check for updates/download updates/update prompt functions compatible with Android 7.x system
* `Improvement` Redesigned settings page (migrated to AndroidX)
* `Improvement` Settings page supports long press on settings options to get detailed information
* `Improvement` Added "Follow System" setting option in night mode (Android 9 and above)
* `Improvement` Application startup screen adapted for night mode
* `Improvement` Added more Material Design Color options to theme color
* `Improvement` Text color of prompt text in home search box adapted for night mode
* `Improvement` Adapted dialog box/text/Fab/AppBar/list items and other components for night mode
* `Improvement` Added numeric identifier to application icon to enhance the user experience of coexistence with multiple open-source versions
* `Improvement` Appropriately lightweighted and theme color compatible icons for list items such as file manager/task panel
* `Improvement` Adapted document/settings/about/theme color/layout analysis and other pages and floating button menu for night mode
* `Improvement` Directly performed layout range analysis when clicking floating button layout analysis button
* `Improvement` Adaptive layout analysis theme (floating window follows application theme, quick settings panel follows system theme)
* `Improvement` Page layout as compatible as possible with RTL (Right-To-Left) layout
* `Improvement` Added icon animation effects on the about page
* `Improvement` Automatically updated year information in copyright statement text on the about page
* `Improvement` Automatically determined and set appropriate work directory after initial installation
* `Improvement` Disabled pinch-to-zoom function on document pages to avoid abnormal document content display
* `Improvement` Simplified task name and path display in relative path on Task Panel list items
* `Improvement` Appropriately abbreviated button text to avoid text overflow in text editor
* `Improvement` Supported resetting the font size setting to the default value in text editor
* `Improvement` Enhanced floating button click response speed
* `Improvement` Reordered layout control information list according to possible frequency of use
* `Improvement` Automatically optimized output format according to selector type when clicking to copy layout control information
* `Improvement` Conveniently obtained resource ID of AutoJs6 through ui.R and auto.R
* `Improvement` Supported returning to the parent directory instead of directly closing the window when selecting files with a floating window and pressing the return key
* `Improvement` Supported digital validity detection and automatic conversion of dot-separated symbols when entering address in client mode to connect to computer
* `Improvement` Added rewrite protection to some global objects and built-in modules (refer to project documentation > Global Object > [Rewrite Protection](https://supermonster003.github.io/AutoJs6-Documentation/#/global?id=%e8%a6%86%e5%86%99%e4%bf%9d%e6%8a%a4))
* `Improvement` Supported string parameters and variable-length parameters in importClass and importPackage
* `Improvement` Supported printing stack trace information when exception occurs in ui.run
* `Improvement` Supported App type parameters and application alias parameters in methods related to operating applications in app module
* `Improvement` Supported url option parameters in app.startActivity, etc. (refer to example code > Application > Intent)
* `Improvement` Supported omission of pre-filled parameters in methods related to asynchronous callbacks in dialogs module
* `Improvement` Returned null instead of throwing exceptions when failing to get IMEI or hardware serial number in device module
* `Improvement` Enhanced text brightness of the log floating window displayed by console.show to improve content recognition
* `Improvement` Supported saving image files with relative paths in ImageWrapper#saveTo
* `Improvement` Redesigned global colors object and added support for HSV / HSL and other color modes (refer to project documentation > [Color](https://supermonster003.github.io/AutoJs6-Documentation/#/color))
* `Dependency` Localized Android Job version 1.4.3
* `Dependency` Localized Android Plugin Client SDK For Locale version 9.0.0
* `Dependency` Localized GitHub API version 1.306
* `Dependency` Added JCIP Annotations version 1.0
* `Dependency` Added AndroidX WebKit version 1.5.0
* `Dependency` Added Commons IO version 2.8.0
* `Dependency` Added Desugar JDK Libs version 2.0.0
* `Dependency` Added Jackson DataBind version 2.13.3
* `Dependency` Added Jaredrummler Android Device Names version 2.1.0
* `Dependency` Added Jaredrummler Animated SVG View version 1.0.6
* `Dependency` Replaced Jrummyapps ColorPicker version 2.1.7 with Jaredrummler ColorPicker version 1.1.0
* `Dependency` Upgraded Android SDK version 32 -> 33
* `Dependency` Upgraded Gradle version 7.5-rc-1 -> 8.0-rc-1
* `Dependency` Upgraded Gradle build tool version 7.4.0-alpha02 -> 8.0.0-alpha09
* `Dependency` Upgraded Kotlin Gradle plugin version 1.6.10 -> 1.8.0-RC2
* `Dependency` Upgraded Android Material version 1.6.0 -> 1.7.0
* `Dependency` Upgraded AndroidX Annotation version 1.3.0 -> 1.5.0
* `Dependency` Upgraded AndroidX AppCompat version 1.4.1 -> 1.4.2
* `Dependency` Upgraded Android Analytics version 13.3.0 -> 14.0.0
* `Dependency` Upgraded Gson version 2.9.0 -> 2.10
* `Dependency` Upgraded Joda Time version 2.10.14 -> 2.12.1
* `Dependency` Upgraded Kotlinx Coroutines version 1.6.1-native-mt -> 1.6.1
* `Dependency` Upgraded OkHttp3 version 3.10.0 -> 5.0.0-alpha.7 -> 5.0.0-alpha.9
* `Dependency` Upgraded Zip4j version 2.10.0 -> 2.11.2
* `Dependency` Upgraded Glide version 4.13.2 -> 4.14.2
* `Dependency` Upgraded JUnit Jupiter version 5.9.0 -> 5.9.1

# v6.1.1

###### 2022/05/31

* `Feature` Check for updates/download updates/update prompt functions (refer to Settings page) (currently not supported on Android 7.x systems)
* `Fix` Issue with the application unable to read/write external storage on Android 10 systems _[`issue #17`](https://github.com/SuperMonster003/AutoJs6/issues/17)_
* `Fix` Issue where long presses on the editor page could cause the application to crash _[`issue #18`](https://github.com/SuperMonster003/AutoJs6/issues/18)_
* `Fix` Issue with the long-press menu 'Delete Row' and 'Copy Row' functions not working on the editor page
* `Fix` Issue with the 'Paste' function missing from the options menu on the editor page
* `Improvement` Resource localization of some exception message strings (en / zh)
* `Improvement` Adjust the button layout of the unsaved content dialog and add color differentiation
* `Dependency` Added GitHub API version 1.306
* `Dependency` Replaced retrofit2-rxjava2-adapter version 1.0.0 with adapter-rxjava2 version 2.9.0

# v6.1.0

###### 2022/05/26 - Package name changed, proceed with caution

* `Hint` Changed the application package name to org.autojs.autojs6 to avoid conflicts with the open-source Auto.js application package name
* `Feature` Added 'Projection Media Permission' switch to the home drawer (Root / ADB method) (experimental switch status detection)
* `Feature` File browser supports displaying hidden files and folders (refer to Settings page)
* `Feature` Forced Root check function (refer to Settings page and example code)
* `Feature` autojs module, for obtaining and manipulating AutoJs6 information (see Sample code > AutoJs6)
* `Feature` tasks module, for managing scheduled tasks (see Sample code > Tasks)
* `Feature` console.launch method, for opening the log page
* `Feature` util.morseCode utility, for Morse code processing (see Sample code > Utilities > Morse code)
* `Feature` util.versionCodes utility, for querying Android version information (see Sample code > Utilities > Android version queries)
* `Feature` util.getClass and related methods, for obtaining Java classes and class names (see Sample code > Utilities > Get classes and class names)
* `Feature` timers.setIntervalExt method, for conditional periodic execution (see Sample code > Timers > Conditional periodic execution)
* `Feature` colors.toInt/rgba and related methods, for color conversion (see Sample code > Images and colors > Basic color conversion)
* `Feature` automator.isServiceRunning/ensureService methods, for checking and ensuring accessibility service availability
* `Feature` automator.lockScreen and related methods, for accessibility actions introduced in Android 9 (see Sample code > Accessibility service > New in Android 9)
* `Feature` automator.headsethook and related methods, for accessibility actions introduced in Android 11 (see Sample code > Accessibility service > New in Android 11)
* `Feature` automator.captureScreen method, for obtaining screenshots through the accessibility service (see Sample code > Accessibility service > Take screenshots)
* `Feature` dialogs.build method supports option parameters such as animation, linkify, etc. (refer to Example Code > Dialogs > Customized Dialogs)
* `Fix` inputHint, itemsSelectedIndex, and other option parameters of dialogs.build behave abnormally
* `Fix` Issue with JsDialog#on('multi_choice') callback parameters
* `Fix` Issue with UiObject#parent().indexInParent() always returning -1 _[`issue #16`](https://github.com/SuperMonster003/AutoJs6/issues/16)_
* `Fix` Issue with Promise.resolve() returned Thenable not being called near the end of the script
* `Fix` Possible spelling errors in package or class names (boardcast -> broadcast / auojs -> autojs)
* `Fix` Issue with images.requestScreenCapture potentially causing application crashes on higher Android versions (API >= 31)
* `Fix` Issue with images.requestScreenCapture potentially causing application crashes when multiple script instances request it simultaneously
* `Fix` Possible deadlock issue when invoking new RootAutomator()
* `Improvement` RootAutomator cannot be instantiated without Root permissions
* `Improvement` Redesigned the 'About Application and Developer' page
* `Improvement` Refactored all built-in JavaScript modules
* `Improvement` Refactored all Gradle build scripts and added a common configuration script (config.gradle)
* `Improvement` Gradle build tools support automatic version number management and automatic naming of build files
* `Improvement` Gradle build tools add task support to append CRC32 digest to build files (appendDigestToReleasedFiles)
* `Improvement` shell calls will write exceptions into the return result instead of directly throwing exceptions (no need for try/catch)
* `Improvement` Replaced original json2 module with Rhino built-in JSON
* `Improvement` auto.waitFor supports timeout parameters
* `Improvement` threads.start supports arrow function parameters
* `Improvement` console.trace supports log level parameters (refer to Example Code > Console > Print Call Stack)
* `Improvement` Enhanced font readability in both normal and night themes for the console using Material Color
* `Improvement` device.vibrate supports vibration patterns and Morse code vibration (refer to Example Code > Device > Vibration Patterns / Morse Code Vibration)
* `Improvement` Adapted read/write permissions for external storage to higher Android versions (API >= 30)
* `Improvement` Saved all instances of ImageWrapper as weak references and automatically recovered them when the script ends (experimental)
* `Dependency` Added CircleImageView version 3.1.0
* `Dependency` Upgraded Android Analytics version 13.1.0 -> 13.3.0
* `Dependency` Upgraded Gradle build tools version 7.3.0-alpha06 -> 7.4.0-alpha02
* `Dependency` Upgraded Android Job version 1.4.2 -> 1.4.3
* `Dependency` Upgraded Android Material version 1.5.0 -> 1.6.0
* `Dependency` Upgraded CrashReport version 2.6.6 -> 4.0.4
* `Dependency` Upgraded Glide version 4.13.1 -> 4.13.2
* `Dependency` Upgraded Joda Time version 2.10.13 -> 2.10.14
* `Dependency` Upgraded Kotlin Gradle plugin version 1.6.10 -> 1.6.21
* `Dependency` Upgraded Kotlinx Coroutines version 1.6.0 -> 1.6.1-native-mt
* `Dependency` Upgraded LeakCanary version 2.8.1 -> 2.9.1
* `Dependency` Upgraded OkHttp3 version 5.0.0-alpha.6 -> 5.0.0-alpha.7
* `Dependency` Upgraded Rhino engine version 1.7.14 -> 1.7.15-SNAPSHOT
* `Dependency` Upgraded Zip4j version 2.9.1 -> 2.10.0
* `Dependency` Removed Groovy JSON version 3.0.8
* `Dependency` Removed Kotlin Stdlib JDK7 version 1.6.21

# v6.0.3

###### 2022/03/19

* `Feature` Multi-language switch function (not yet perfect)
* `Feature` recorder module, for timing (see Sample code > Timer)
* `Feature` Accessibility service supports automatic enabling through "Modify secure settings permission", with a corresponding settings switch
* `Fix` Issue with quick settings panel not automatically collapsing after clicking relevant icons (tentative fix) _[`issue #7`](https://github.com/SuperMonster003/AutoJs6/issues/7)_
* `Fix` Issue where AutoJs6 might crash when the toast is forced to display
* `Fix` Issue with AutoJs6 possibly crashing when the Socket transmission data header information is incomplete
* `Improvement` Automatically enable accessibility services according to option settings when starting or restarting AutoJs6
* `Improvement` Attempt to automatically enable accessibility services when the floating button switch is turned on
* `Improvement` Added corresponding English translations for all resource file elements
* `Improvement` Adjusted the home drawer layout and reduced spacing between entries
* `Improvement` Added synchronization of foreground service status switch in the home drawer
* `Improvement` Synchronize switch status on demand immediately when the home drawer is expanded
* `Improvement` Added status detection and result prompts for displaying pointer position
* `Improvement` Supported 64-bit operating systems (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `Improvement` Applied transparency settings simultaneously when initializing the floating button (no need to click to apply transparency)
* `Improvement` Added detection of whether the file is example code and result prompt when resetting file content
* `Improvement` Transferred plugin download address from GitHub to JsDelivr
* `Dependency` Added Zeugma Solutions LocaleHelper version 1.5.1
* `Dependency` Upgraded Android SDK version 31 -> 32
* `Dependency` Upgraded Kotlinx Coroutines version 1.6.0-native-mt -> 1.6.0
* `Dependency` Upgraded OpenCV version 3.4.3 -> 4.5.4 -> 4.5.5 (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `Dependency` Upgraded OkHttp3 version 3.10.0 -> 5.0.0-alpha.4 -> 5.0.0-alpha.6
* `Dependency` Upgraded Gradle build tools version 7.2.0-beta01 -> 7.3.0-alpha06
* `Dependency` Upgraded Auto.js-ApkBuilder version 1.0.1 -> 1.0.3
* `Dependency` Upgraded Glide Compiler version 4.12.0 -> 4.13.1
* `Dependency` Upgraded Gradle version 7.4-rc-2 -> 7.4.1
* `Dependency` Upgraded Gson version 2.8.9 -> 2.9.0
* `Dependency` Downgraded Android Material version 1.6.0-alpha02 -> 1.5.0

# v6.0.2

###### 2022/02/05

* `Feature` images.bilateralFilter method, for bilateral image filtering
* `Fix` Issue where multiple calls to toast only took effect on the last call
* `Fix` Issue where toast.dismiss might not work
* `Fix` Issues with client mode and server mode switches possibly not working properly
* `Fix` Issues with client mode and server mode switch statuses not refreshing properly
* `Fix` Issue with parsing UI mode text elements on Android 7.x (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`issue #4`](https://github.com/SuperMonster003/AutoJs6/issues/4)_ _[`issue #9`](https://github.com/SuperMonster003/AutoJs6/issues/9)_
* `Improvement` Ignore sleep's ScriptInterruptedException
* `Dependency` Added AndroidX AppCompat (Legacy) version 1.0.2
* `Dependency` Upgraded AndroidX AppCompat version 1.4.0 -> 1.4.1
* `Dependency` Upgraded AndroidX Preference version 1.1.1 -> 1.2.0
* `Dependency` Upgraded Rhino engine version 1.7.14-SNAPSHOT -> 1.7.14
* `Dependency` Upgraded OkHttp3 version 3.10.0 -> 5.0.0-alpha.3 -> 5.0.0-alpha.4
* `Dependency` Upgraded Android Material version 1.6.0-alpha01 -> 1.6.0-alpha02
* `Dependency` Upgraded Gradle build tools version 7.2.0-alpha06 -> 7.2.0-beta01
* `Dependency` Upgraded Gradle version 7.3.3 -> 7.4-rc-2

# v6.0.1

###### 2022/01/01

* `Feature` Support for VSCode plugin connection in client (LAN) and server (LAN/ADB) modes (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Feature` base64 module, for Base64 encoding and decoding (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Feature` isInteger/isNullish/isObject/isPrimitive/isReference global methods, for type checking
* `Feature` Compatibility implementation (polyfill) of Object.getOwnPropertyDescriptors
* `Feature` Compatibility implementation (polyfill) of Array.prototype.flat
* `Improvement` global.sleep supports random ranges and negative arguments
* `Improvement` global.toast supports duration settings, forced replacement and dismiss
* `Improvement` Globalized package name objects (okhttp3/androidx/de)
* `Dependency` Upgraded Android Material version 1.5.0-beta01 -> 1.6.0-alpha01
* `Dependency` Upgraded Gradle build tools version 7.2.0-alpha04 -> 7.2.0-alpha06
* `Dependency` Upgraded Kotlinx Coroutines version 1.5.2-native-mt -> 1.6.0-native-mt
* `Dependency` Upgraded Kotlin Gradle plugin version 1.6.0 -> 1.6.10
* `Dependency` Upgraded Gradle version 7.3 -> 7.3.3

# v6.0.0

###### 2021/12/01

* `Feature` Added a restart app button at the bottom of the home drawer
* `Feature` Added switches for ignoring battery optimization/showing on top of other apps in the home drawer
* `Fix` Fixed issue where initial installation caused theme color rendering issues in some areas
* `Fix` Fixed issue where the project could not be built when the sign.property file does not exist
* `Fix` Fixed incorrect month storage/read errors for one-time tasks in the scheduled task panel
* `Fix` Fixed issue where switch colors in the app settings page did not change with the theme
* `Fix` Fixed issue where packing plugins could not be detected and invalid plugin download addresses
* `Fix` Fixed issue where the switch state of 'View Usage Stats Permission' in the home drawer might not sync
* `Fix` Fixed potential Mat memory leak issue in TemplateMatching.fastTemplateMatching
* `Improvement` Enhanced compatibility of ViewUtil.getStatusBarHeight
* `Improvement` Removed user login related modules and layout placeholders from the home drawer
* `Improvement` Removed the community and market tabs from the home page and improved layout alignment
* `Improvement` Modified default switch states for some settings options
* `Improvement` Added SinceDate to the About page and optimized copyright display
* `Improvement` Upgraded JSON module to the 2017-06-12 version and integrated cycle.js
* `Improvement` Removed automatic update check functionality when Activity is brought to the foreground and removed related update check buttons
* `Improvement` Improved internal logic of AppOpsKt#isOpPermissionGranted
* `Improvement` Enhanced security of ResourceMonitor using ReentrantLock (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `Improvement` Replaced JCenter repositories with Maven Central and other repositories
* `Improvement` Extracted and removed duplicate local library files
* `Dependency` Localized CrashReport version 2.6.6
* `Dependency` Localized MutableTheme version 1.0.0
* `Dependency` Added AndroidX Preference version 1.1.1
* `Dependency` Added AndroidX SwipeRefreshLayout version 1.1.0
* `Dependency` Upgraded Android SDK version 28 -> 30 -> 31
* `Dependency` Upgraded Android Analytics version 7.0.0 -> 13.1.0
* `Dependency` Upgraded Android Annotations version 4.5.2 -> 4.8.0
* `Dependency` Upgraded Gradle build tools version 3.2.1 -> 4.1.0 -> 7.0.3 -> 7.2.0-alpha04
* `Dependency` Upgraded Android Job version 1.2.6 -> 1.4.2
* `Dependency` Upgraded Android Material version 1.1.0-alpha01 -> 1.5.0-beta01
* `Dependency` Upgraded AndroidX MultiDex version 2.0.0 -> 2.0.1
* `Dependency` Upgraded Apache Commons Lang3 version 3.6 -> 3.12.0
* `Dependency` Upgraded AndroidX AppCompat version 1.0.2 -> 1.4.0
* `Dependency` Upgraded ButterKnife Gradle plugin version 9.0.0-rc2 -> 10.2.1 -> 10.2.3
* `Dependency` Upgraded ColorPicker version 2.1.5 -> 2.1.7
* `Dependency` Upgraded Espresso Core version 3.1.1-alpha01 -> 3.5.0-alpha03
* `Dependency` Upgraded EventBus version 3.0.0 -> 3.2.0
* `Dependency` Upgraded Glide Compiler version 4.8.0 -> 4.12.0
* `Dependency` Upgraded Gradle Build Tool version 29.0.2 -> 30.0.2
* `Dependency` Upgraded Gradle version 4.10.2 -> 6.5 -> 7.0.2 -> 7.3
* `Dependency` Upgraded Groovy-Json plugin version 3.0.7 -> 3.0.8
* `Dependency` Upgraded Gson version 2.8.2 -> 2.8.9
* `Dependency` Upgraded Java version 8 -> 11 -> 16
* `Dependency` Upgraded Joda Time version 2.9.9 -> 2.10.13
* `Dependency` Upgraded JUnit version 4.12 -> 4.13.2
* `Dependency` Upgraded Kotlin Gradle plugin version 1.3.10 -> 1.4.10 -> 1.6.0
* `Dependency` Upgraded Kotlinx Coroutines version 1.0.1 -> 1.5.2-native-mt
* `Dependency` Upgraded LeakCanary version 1.6.1 -> 2.7
* `Dependency` Upgraded LicensesDialog version 1.8.1 -> 2.2.0
* `Dependency` Upgraded Material Dialogs version 0.9.2.3 -> 0.9.6.0
* `Dependency` Upgraded OkHttp3 version 3.10.0 -> 5.0.0-alpha.2 -> 5.0.0-alpha.3
* `Dependency` Upgraded ReactiveX RxJava2 RxAndroid version 2.0.1 -> 2.1.1
* `Dependency` Upgraded ReactiveX RxJava2 version 2.1.2 -> 2.2.21
* `Dependency` Upgraded Retrofit2 Converter Gson version 2.3.0 -> 2.9.0
* `Dependency` Upgraded Retrofit2 Retrofit version 2.3.0 -> 2.9.0
* `Dependency` Upgraded Zip4j version 1.3.2 -> 2.9.1
* `Dependency` Upgraded Rhino engine version 1.7.7.2 -> 1.7.13 -> 1.7.14-SNAPSHOT
* `Dependency` Upgraded OpenCV version 3.4.3 -> 4.5.4