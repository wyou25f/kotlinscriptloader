(()=>{"use strict";const O="wyou25f",R="kotlinscriptloader",GH="https://github.com/"+O+"/"+R,API="https://api.github.com/repos/"+O+"/"+R,$=s=>document.querySelector(s),app=$("#app"),esc=s=>String(s??"").replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c])),dt=s=>s?new Date(s).toLocaleString("ru-RU",{dateStyle:"medium",timeStyle:"short"}):"",sh=s=>(s||"").slice(0,7);let SITE_DATA=null;async function loadStatic(name){let r=await fetch("./"+name,{cache:"no-store"});if(!r.ok)throw Error(name+" HTTP "+r.status);return r.json()}async function get(p){if(!SITE_DATA){let r=await fetch("./data.json",{cache:"no-store"});if(!r.ok)throw Error("Site data HTTP "+r.status);SITE_DATA=await r.json()}if(p==="")return SITE_DATA.repo;if(p.startsWith("/branches"))return SITE_DATA.branches;if(p.startsWith("/releases/latest"))return SITE_DATA.release;if(p.startsWith("/commits?"))return SITE_DATA.commits;throw Error("Unknown site data request: "+p)}function ext(u,t){return '<a class="small-link" href="'+u+'" target="_blank" rel="noreferrer">'+t+' ↗</a>'}function feat(i,t,d){const paths={"⌁":'<path d="M4 8h8l3 8h5"/><path d="M4 16h5l3-8h8"/>',"◷":'<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',"▤":'<rect x="4" y="4" width="16" height="16" rx="2"/><path d="M8 8h8M8 12h8M8 16h5"/>',"◇":'<path d="M12 3 21 12 12 21 3 12 12 3Z"/><path d="M8 12h8M12 8v8"/>',"✳":'<path d="M12 3v18M3 12h18M5.6 5.6l12.8 12.8m0-12.8L5.6 18.4"/>',"⌘":'<rect x="8" y="8" width="8" height="8" rx="2"/><path d="M8 3v5m8-5v5M8 16v5m8-5v5M3 8h5m8 0h5M3 16h5m8 0h5"/>',"◎":'<circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="4"/><path d="m16 8 4-4"/>',"↻":'<path d="M20 7v5h-5"/><path d="M20 12a8 8 0 1 0 1 4"/>',"♙":'<path d="M12 3 20 7v5c0 5-3.5 8-8 9-4.5-1-8-4-8-9V7l8-4Z"/><path d="m8 12 3 3 5-6"/>',"⌂":'<path d="m3 11 9-8 9 8v9H3z"/><path d="M9 20v-6h6v6"/>'};return '<article class="card"><div class="icon"><svg class="feature-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">'+(paths[i]||paths["⌂"])+'</svg></div><h3>'+t+'</h3><p>'+d+'</p></article>'}function shell(k,t,d,b){app.innerHTML='<div class="container"><section class="page-hero"><span class="eyebrow">'+k+'</span><h1 class="page-title">'+t+'</h1><p>'+d+'</p></section><section class="content">'+b+'</section></div>'}
async function home(){
  let bs=[],repo=null,rel=null;
  const result=await Promise.allSettled([get("/branches"),get(""),get("/releases/latest")]);
  if(result[0].status==="fulfilled")bs=result[0].value||[];
  if(result[1].status==="fulfilled")repo=result[1].value;
  if(result[2].status==="fulfilled")rel=result[2].value;
  const branchStat=bs.length?String(bs.filter(branch=>branch.name==="main"||branch.name.startsWith("compat/")).length):"—";
  const starStat=repo&&Number.isFinite(repo.stargazers_count)?repo.stargazers_count.toLocaleString("ru-RU"):"—";
  const releaseStat=rel&&rel.tag_name?esc(rel.tag_name):"пока нет";
  app.innerHTML='<div class="container home-page">'+
    '<section class="hero home-hero"><div class="home-hero-copy">'+
      '<span class="eyebrow">PAPER SERVER · KOTLIN SCRIPTING RUNTIME</span>'+
      '<h1>Добавляй возможности серверу.<br><span class="gradient">Пиши на Kotlin.</span></h1>'+
      '<p class="lead">KotlinScriptLoader (KSL) — Paper-плагин и runtime для .kts-скриптов. Создавай игровые механики, команды и автоматизацию прямо на сервере, используя Kotlin и API Bukkit/Paper — без отдельного JAR для каждой небольшой идеи.</p>'+
      '<div class="actions"><a class="btn primary" href="./download.html">↓ Скачать KSL</a><a class="btn" href="./docs.html">Начать с документации →</a><a class="btn" href="./about.html">Как это работает</a></div>'+
      '<div class="home-target"><i></i><span><b>Основная ветка:</b> Paper 1.21.1 · Java 21</span><a href="./branches.html">Другие линии совместимости ↗</a></div>'+
    '</div><div class="terminal home-code"><div class="terminal-head"><div class="terminal-dots"><i></i><i></i><i></i></div><span>scripts/hello.kts</span><b>KOTLIN</b></div><pre><span class="muted">// Первый скрипт KSL</span>\n<span class="code-purple">onEvent</span>&lt;PlayerJoinEvent&gt; {\n    player.sendRichMessage(\n        <span class="ok">"&lt;green&gt;Welcome, &lt;white&gt;"</span> +\n        player.name + <span class="ok">"&lt;/white&gt;!&lt;/green&gt;"</span>\n    )\n}\n\n<span class="muted">// В консоли сервера</span>\n<span class="code-cyan">/ksl reload</span>\n<span class="ok">✓ Скрипт загружен</span></pre><div class="terminal-foot"><span><i></i> .kts · Kotlin Script</span><span>Paper API context</span></div></div></section>'+
    '<section class="home-quickstart"><div><span class="eyebrow">QUICK START</span><h2>Три шага до первого скрипта</h2><p>Не нужно изучать весь API перед стартом — начни с небольшого сценария.</p></div><div class="home-quickstart-steps"><a href="./download.html"><b>01</b><span><strong>Установи KSL</strong><small>Выбери сборку под Minecraft и Java</small></span><i>→</i></a><a href="'+GH+'/blob/main/docs/01-scripts.md"><b>02</b><span><strong>Создай .kts-файл</strong><small>Посмотри минимальный пример и контекст</small></span><i>→</i></a><a href="./docs.html"><b>03</b><span><strong>Изучи нужный API</strong><small>Найди события, команды или базы данных</small></span><i>→</i></a></div></section>'+
    '<section class="home-live-stats"><div class="home-stat"><strong>'+branchStat+'</strong><span>публичные ветки</span></div><div class="home-stat"><strong>'+starStat+'</strong><span>GitHub stars</span></div><div class="home-stat"><strong>'+releaseStat+'</strong><span>последний релиз</span></div><a class="home-stat-link" href="'+GH+'/commits/main">История разработки ↗</a></section>'+
    '<section class="section home-intro"><div><span class="eyebrow">WHAT IS KSL</span><h2>Не отдельный язык.<br><span class="gradient">Kotlin внутри твоего сервера.</span></h2></div><div class="home-intro-copy"><p>KSL запускает Kotlin Script-файлы с расширением <code>.kts</code> в контексте Paper-сервера. Ты пишешь обычный Kotlin, а KSL предоставляет удобные точки входа для событий, команд, задач и серверных API.</p><p>Это подходит для функций, которые хочется быстро создать, проверить и изменить: от приветствия игрока до игровых систем. Для крупных библиотек и повторно используемой логики предусмотрены аддоны на Kotlin или Java.</p><a class="card-link" href="./about.html">Подробнее об архитектуре →</a></div></section>'+
    '<section class="section home-features"><div class="home-section-heading"><span class="eyebrow">WHAT YOU CAN BUILD</span><h2>Инструменты для реальных задач сервера</h2><p>Скрипты не ограничиваются сообщениями при входе. KSL объединяет игровые API и управление жизненным циклом кода.</p></div><div class="grid home-feature-grid">'+
      feat("⌁","События и команды","Обрабатывай события Bukkit/Paper, создавай команды, проверяй аргументы и permissions.")+
      feat("◷","Задачи и потоки","Запускай sync/async задачи, задержки и повторения; управляй ими и отменяй при выгрузке скрипта.")+
      feat("▤","Данные и конфигурация","Используй YAML, persist/table и SQL-хранилища SQLite, MySQL или MariaDB.")+
      feat("◇","Предметы и инвентари","Собирай ItemStack через builder, работай с GUI, PersistentDataContainer и NBT.")+
      feat("✳","Звук и частицы","Создавай последовательности звуков, формы частиц и игровые эффекты через DSL.")+
      feat("⌘","Аддоны и интеграции","Расширяй контекст скриптов, публикуй сервисы и подключай необязательные интеграции.")+
      feat("◎","Декларативная Automation","Загружай YAML/TOML расписания, вызывающие только заранее зарегистрированные обработчики.")+
      feat("↻","Accounts и сессии","Используй JDBC account store с PBKDF2, хешированными токенами и отдельными таблицами аддонов.")+
      feat("♙","Защита и контроль доступа","Strict class deny list, блокировка опасных консольных команд, ограниченный SQL, проверяемый TLS и rate limiting для аккаунтов.")+
      feat("♙","Несколько SQL backends","Работай с SQLite, MySQL/MariaDB и PostgreSQL; экспериментальный PostEmberDB client пока loopback-only.")+
      feat("⌂","Диагностика и IDE","Проверяй скрипты, lifecycle и ошибки через doctor, runtime diagnostics и IntelliJ companion.")+
    '</div></section>'+
    '<section class="section home-lifecycle"><div class="home-section-heading"><span class="eyebrow">SCRIPT LIFECYCLE</span><h2>От файла до работающей механики</h2><p>Компиляция и выполнение связаны с управлением ресурсами скрипта.</p></div><div class="home-steps">'+
      '<article class="home-step"><span>01</span><h3>Напиши .kts</h3><p>Создай Kotlin-файл в папке scripts и используй контекст сервера.</p></article>'+
      '<article class="home-step"><span>02</span><h3>Скомпилируй</h3><p>Kotlin Scripting проверит исходник; компиляционная работа вынесена из главного потока.</p></article>'+
      '<article class="home-step"><span>03</span><h3>Загрузи</h3><p>Скрипт регистрирует события, команды, задачи и другие ресурсы.</p></article>'+
      '<article class="home-step"><span>04</span><h3>Обнови</h3><p>Перезагружай все скрипты или только изменённые; ресурсы старой версии очищаются при выгрузке.</p></article></div>'+
      '<div class="home-command-row"><code>/ksl reload</code><span>все скрипты</span><code>/ksl reload changed</code><span>только изменённые</span><code>/ksl validate</code><span>проверка без загрузки</span></div></section>'+
    '<section class="section home-paths"><div class="home-section-heading"><span class="eyebrow">CHOOSE YOUR WORKFLOW</span><h2>С чего начать</h2></div><div class="grid">'+
      '<article class="card home-path-card"><span class="pill">SERVER OWNER</span><h3>Хочу установить KSL</h3><p>Проверь версию Paper и Java, выбери подходящую ветку и скачай JAR.</p><a class="card-link" href="./download.html">Открыть загрузки →</a></article>'+
      '<article class="card home-path-card"><span class="pill">SCRIPT AUTHOR</span><h3>Хочу написать скрипт</h3><p>Начни с установки, структуры .kts-файлов, событий и первой команды.</p><a class="card-link" href="'+GH+'/blob/main/docs/01-scripts.md">Книга I · Скрипты ↗</a></article>'+
      '<article class="card home-path-card"><span class="pill">ADDON DEVELOPER</span><h3>Хочу расширить KSL</h3><p>Создай Kotlin/Java-плагин, подключи Public API и добавь сервис или собственный DSL.</p><a class="card-link" href="'+GH+'/blob/main/docs/02-addons.md">Книга II · Аддоны ↗</a></article></div></section>'+
    '<section class="section home-ide-promo"><div class="home-section-heading"><span class="eyebrow">BUILD WITH THE RIGHT TOOLS</span><h2>Пиши аддоны в удобной среде</h2><p>Для Kotlin рекомендуем IntelliJ IDEA. VS Code подойдёт как универсальный редактор и более лёгкая альтернатива.</p></div><div class="home-ide-mini-grid"><a href="./development.html" class="home-ide-mini"><img src="./assets/ide-intellij.svg" alt=""><span><b>IntelliJ IDEA</b><small>Лучший выбор для Kotlin</small></span></a><a href="./development.html" class="home-ide-mini"><img src="./assets/ide-vscode.svg" alt=""><span><b>Visual Studio Code</b><small>Гибкая альтернатива</small></span></a></div><a class="card-link" href="./development.html">Сравнить редакторы и настроить проект →</a></section>'+
    '<section class="home-bottom-cta"><div><span class="eyebrow">EXPLORE KSL</span><h2>Посмотри, как устроен проект</h2><p>Исходники, руководства, история коммитов и сборки совместимых линий — в одном месте.</p></div><div class="actions"><a class="btn primary" href="./download.html">Скачать</a><a class="btn" href="./source.html">Исходники</a><a class="btn" href="./changelog.html">Changelog</a></div></section>'+
    '<div class="notice home-safety"><b>Важно о безопасности.</b> Скрипты выполняются внутри JVM-процесса Minecraft-сервера. KSL не является изолированной средой для недоверенного кода. Доступ к папке scripts и загрузке скриптов следует давать только доверенным администраторам.</div>'+
  '</div>';
}
async function about(){
  const body=[
    '<section class="about-hero"><div class="about-hero-copy"><span class="eyebrow">KOTLIN SCRIPT RUNTIME FOR PAPER</span><h2>Серверные механики.<br><span class="gradient">На Kotlin. Без лишнего цикла сборки.</span></h2><p>KotlinScriptLoader запускает Kotlin <code>.kts</code>-скрипты внутри Paper-сервера. Создавай события, команды, GUI, автоматизацию и интеграции, а затем проверяй и перезагружай их без пересборки отдельного плагина.</p><div class="about-hero-actions"><a class="btn primary" href="./download.html">Скачать KSL</a><a class="btn" href="'+GH+'/blob/main/docs/01-scripts.md">Открыть руководство ↗</a></div><div class="about-hero-tags"><span>Paper 1.21.1</span><span>Java 21</span><span>Kotlin 2.0.21</span><span>API v19</span></div></div><aside class="about-version-card"><div class="about-version-mark">K</div><span class="eyebrow">CURRENT DEVELOPMENT</span><strong>1.2.2</strong><span class="about-dev-status">IN DEVELOPMENT · NOT PUBLISHED</span><p>Новая линия API и улучшения надёжности. Стабильный релиз и development-сборки разделены.</p><a class="card-link" href="./changelog.html">История изменений →</a></aside></section>',
    '<section class="about-section"><div class="home-section-heading"><span class="eyebrow">THE IDEA</span><h2>Что такое KSL</h2><p>KSL — не отдельный язык и не замена всему Bukkit API. Это Kotlin scripting runtime, DSL и набор управляемых инструментов поверх Paper.</p></div><div class="about-value-grid"><article><span class="about-value-icon">01</span><h3>Пиши скрипты</h3><p>Используй Kotlin, типизацию, функции и знакомые конструкции языка в файлах <code>.kts</code>.</p></article><article><span class="about-value-icon">02</span><h3>Проверяй быстро</h3><p>Компиляция и команда <code>/ksl validate</code> помогают найти ошибки до выполнения скрипта.</p></article><article><span class="about-value-icon">03</span><h3>Перезагружай безопаснее</h3><p>Ресурсы скрипта учитываются в runtime lifecycle и освобождаются при выгрузке поколения.</p></article></div></section>',
    '<section class="about-section"><div class="home-section-heading"><span class="eyebrow">EXECUTION PIPELINE</span><h2>От файла до работающей механики</h2><p>Сборка и выполнение разделены: тяжёлая компиляция работает в compile workers, а игровые операции должны соблюдать правила потоков Bukkit.</p></div><div class="about-flow"><article><span>01 / SOURCE</span><b>.kts</b><p>Файл в папке scripts.</p></article><i>→</i><article><span>02 / COMPILE</span><b>Kotlin compiler</b><p>Проверка и подготовка исполняемого скрипта.</p></article><i>→</i><article><span>03 / GENERATION</span><b>Script context</b><p>Изолированный runtime scope поколения.</p></article><i>→</i><article><span>04 / RUNTIME</span><b>Managed resources</b><p>События, задачи, команды и GUI.</p></article></div><div class="about-callout"><b>Важная граница:</b> фоновая компиляция не означает, что Bukkit API можно вызывать из любого потока. Изменения мира, игроков, сущностей и инвентарей должны выполняться на основном потоке сервера.</div></section>',
    '<section class="about-section"><div class="home-section-heading"><span class="eyebrow">TOOLKIT</span><h2>Что можно создавать</h2><p>Основные возможности KSL сгруппированы по задачам серверной разработки.</p></div><div class="about-tool-grid"><article class="card"><img src="./assets/icon-runtime.svg" width="38" height="38" alt="" loading="lazy"><h3>События и команды</h3><p>Typed event handlers, команды, аргументы, permissions, placeholders и lifecycle-очистка.</p></article><article class="card"><img src="./assets/icon-automation.svg" width="38" height="38" alt="" loading="lazy"><h3>Задачи и автоматизация</h3><p>Sync/async scheduler, repeating tasks, worker pool, scoped automation и отмена при unload.</p></article><article class="card"><img src="./assets/icon-data.svg" width="38" height="38" alt="" loading="lazy"><h3>Данные и базы</h3><p>YAML, TOML, JSON/JSONC, CSV, SQLite, MySQL/MariaDB и PostgreSQL.</p></article><article class="card"><div class="icon">◇</div><h3>GUI, предметы и NBT</h3><p>Inventory GUI, item builders, PersistentDataContainer, detached NBT и binary NBT files.</p></article><article class="card"><div class="icon">✳</div><h3>Мир и эффекты</h3><p>Звуковые последовательности, particle shapes, entity builders и WorldEdit schematics.</p></article><article class="card"><div class="icon">◈</div><h3>Расширения и API</h3><p>KSLAPI, typed topics/services, addon scopes, hooks и переиспользуемые библиотеки.</p></article></div></section>',
    '<section class="about-section"><div class="home-section-heading"><span class="eyebrow">LIFECYCLE & API</span><h2>Ресурсы принадлежат своему владельцу</h2><p>В KSL жизненный цикл — часть API, а не задача, которую нужно вручную помнить после каждого reload.</p></div><div class="about-lifecycle-grid"><div><h3>Script generations</h3><ul><li>Каждая успешная версия скрипта получает собственное поколение.</li><li>Listeners, tasks, commands, GUI и другие ресурсы связываются с владельцем.</li><li>Устаревший контекст не может регистрировать ресурсы в новом поколении.</li><li>При ошибке инициализации KSL очищает частичные регистрации и может восстановить предыдущий скомпилированный вариант.</li></ul></div><div><h3>Addon scopes</h3><ul><li>Child scopes закрываются вместе с родителем.</li><li>Ресурсы освобождаются в обратном порядке регистрации.</li><li>Typed event topics и service keys проверяются во время выполнения.</li><li>Асинхронный reload API возвращает явный результат через CompletableFuture.</li></ul></div></div><div class="about-callout"><b>Ограничение восстановления:</b> повторный запуск предыдущего скрипта не откатывает уже совершённые изменения мира, внешние запросы или подтверждённые транзакции БД.</div></section>',
    '<section class="about-section"><div class="home-section-heading"><span class="eyebrow">EXTENSIBILITY</span><h2>Три уровня расширения</h2><p>Выбирай подход по масштабу и назначению своей задачи.</p></div><div class="about-extension-grid"><article class="card"><span class="pill">LEVEL 01</span><h3>Kotlin script</h3><p>Игровая механика, команда, событие, расписание или небольшая автоматизация конкретного сервера.</p><a class="card-link" href="'+GH+'/blob/main/docs/01-scripts.md">Книга I · Скрипты ↗</a></article><article class="card"><span class="pill">LEVEL 02</span><h3>Library / MesLib2</h3><p>Общий код и повторно используемые модули, которые нужны нескольким скриптам.</p><a class="card-link" href="'+GH+'/blob/main/docs/01-scripts.md">Runtime и библиотеки ↗</a></article><article class="card"><span class="pill">LEVEL 03</span><h3>Kotlin / Java addon</h3><p>Самостоятельный сервис, интеграция, собственные зависимости или расширение публичного API.</p><a class="card-link" href="'+GH+'/blob/main/docs/02-addons.md">Книга II · Addons ↗</a></article></div></section>',
    '<section class="about-section"><div class="home-section-heading"><span class="eyebrow">ADMIN WORKFLOW</span><h2>Полезные команды</h2><p>Большинство административных команд требуют permission <code>ksl.admin</code>.</p></div><div class="about-command-grid"><div><code>/ksl reload</code><span>Перезагрузить все скрипты.</span></div><div><code>/ksl reload &lt;script-id&gt;</code><span>Перезагрузить один скрипт.</span></div><div><code>/ksl reload changed</code><span>Перезагрузить только изменённые.</span></div><div><code>/ksl validate [script-id]</code><span>Проверить компиляцию без выполнения.</span></div><div><code>/ksl doctor</code><span>Диагностика окружения.</span></div><div><code>/ksl errors</code><span>Недавние ошибки и коды.</span></div><div><code>/ksl runtime</code><span>Состояние потоков и ресурсов runtime.</span></div><div><code>/ksl language</code><span>Язык сообщений сервера.</span></div></div></section>',
    '<section class="about-section about-security"><div><span class="eyebrow">SECURITY MODEL</span><h2>Честно о безопасности</h2><p><b>Sandbox KSL не является изоляцией JVM-процесса.</b> Скрипты выполняются внутри Minecraft-сервера с правами процесса. Strict-режим добавляет фильтрацию исходника и deny-list классов; также доступны ограничения SQL, блокировка консольных команд и защита учётных данных. Эти меры уменьшают риск случайного опасного кода, но не делают враждебные скрипты безопасными.</p><p>Запускай код только от доверенных авторов, ограничивай доступ к папке <code>scripts/</code> и административным permissions. Для настоящей изоляции используй отдельный процесс или контейнер.</p><a class="card-link" href="'+GH+'/blob/main/SECURITY.md">Политика безопасности и сообщения об уязвимостях ↗</a></section>',
    '<section class="about-section about-faq"><div class="home-section-heading"><span class="eyebrow">FAQ</span><h2>Перед началом</h2></div><div class="about-faq-grid"><article><h3>Какой сервер нужен?</h3><p>Основная ветка рассчитана на Paper 1.21.1 и Java 21. Для других поколений Minecraft выбирай отдельную compat-ветку.</p></article><article><h3>Нужно ли знать Kotlin?</h3><p>Да, базовые знания Kotlin помогут писать и отлаживать скрипты. В документации есть пошаговые примеры.</p></article><article><h3>Можно ли запускать чужие скрипты?</h3><p>Не считай sandbox изоляцией. Проверяй исходный код и запускай только то, чему доверяешь.</p></article><article><h3>Можно ли использовать KSL в production?</h3><p>Да, для поддерживаемой платформы и доверенного кода. Сначала проверь конкретную ветку, Java и статус релиза.</p></article></div></section>',
    '<section class="about-next"><div><span class="eyebrow">GET STARTED</span><h2>Сначала выбери совместимую сборку. Затем напиши первый скрипт.</h2><p>Ветка, версия Java и документация должны соответствовать твоему серверу.</p></div><div class="actions"><a class="btn primary" href="./download.html">Центр загрузок</a><a class="btn" href="./branches.html">Ветки и совместимость</a><a class="btn" href="'+GH+'/blob/main/docs/01-scripts.md">Начать с Книги I ↗</a></div></section>'
  ].join("");
  shell("ABOUT KSL","О проекте <span class=\"gradient\">KotlinScriptLoader</span>","Kotlin scripting runtime для Paper: архитектура, возможности, API, жизненный цикл скриптов и модель безопасности.",body);
}
async function branches(){
  shell("BRANCH DIRECTORY","Ветки и <span class=\"gradient\">совместимость</span>","Выбери линию KSL под поколение Minecraft, API Paper и версию Java. Ниже указаны базовые профили и границы CI-проверок.",'<div id="branch-list" class="loading">Получаем ветки и сборки…</div>');
  try{
    await get("");
    const builds=SITE_DATA.builds||{};
    const publicBranches=(SITE_DATA.branches||[]).filter(b=>b.name==="main"||b.name.startsWith("compat/"));
    const info={
      "main":{kind:"Основная разработка",description:"Главная ветка проекта: новые функции, изменения API и основная разработка KSL. Не предназначена для запуска на всех старых версиях Minecraft.",target:"Paper 1.21.1",java:"Java 21 · bytecode 21",scope:"Основная линия для новых серверов Paper 1.21.1.",order:0},
      "compat/mc-lts":{kind:"LTS · долгосрочная поддержка",description:"LTS означает Long-Term Support — линия с акцентом на стабильность и повторяемые проверки на поддерживаемых Paper-релизах.",target:"Paper 1.21.1 и 1.21.11",java:"Java 21 · bytecode 21",scope:"Отдельная поддерживаемая линия для Paper 1.21.x. CI включает матрицу серверных версий и интеграционные проверки.",order:1},
      "compat/mc-1.16.5-1.21":{kind:"Совместимость",description:"Линия для серверов поколения 1.16.5–1.21.x. Собирается против базового Paper 1.16.5 API с более низким целевым байткодом.",target:"Paper 1.16.5–1.21.x",java:"Java 16+ · bytecode 16",scope:"Серверу нужна Java, которую требует его версия Minecraft: новые версии могут требовать Java 21. Bytecode 16 не отменяет требования самого сервера.",order:2},
      "compat/mc-1.18-plus":{kind:"Совместимость",description:"Отдельная линия, собранная против Paper 1.18.2 API и предназначенная для Paper 1.18.2 и новее в пределах совместимости используемых API.",target:"Paper 1.18.2+",java:"Java 17+ · bytecode 17",scope:"Минимум Java для запуска KSL — 17, но новые версии Minecraft могут требовать более новую Java. CI проверяет сборку и выбранный API baseline, а не каждую версию сервера.",order:3},
      "compat/mc-26.4-plus-java25":{kind:"Новая платформа",description:"Отдельная линия для нового поколения Paper с обновлённым Kotlin toolchain и Java 25.",target:"Paper 26.4.1+",java:"Java 25 · bytecode 25",scope:"Используй только с сервером и окружением Java 25. Это самостоятельная современная линия, а не JAR для старых серверов.",order:4},
      "compat/mc-1.12.2-1.16.4-java11":{kind:"Legacy compatibility",description:"Линия для старых серверов Minecraft 1.12.2–1.16.4 с отдельным целевым байткодом Java 11.",target:"Paper 1.12.2–1.16.4",java:"Java 11 · bytecode 11",scope:"Workflow включает настоящий runtime smoke test на Paper 1.12.2. Это подтверждает запуск на тестовой базовой версии, но не означает, что каждая промежуточная сборка Paper проверяется отдельно.",order:5},
      "compat/mc-1.8-1.11-java8":{kind:"Legacy compatibility",description:"Самая старая линия KSL: адаптация под старый Bukkit/Paper API и Java 8 bytecode.",target:"Paper 1.8–1.11",java:"Java 8 · bytecode 8",scope:"Workflow включает runtime smoke test на Paper 1.8.8. API, появившиеся в новых Bukkit, не должны напрямую ломать загрузку на этой линии.",order:6}
    };
    const ordered=publicBranches.slice().sort((a,b)=>(info[a.name]?.order??99)-(info[b.name]?.order??99)||a.name.localeCompare(b.name));
    const card=b=>{
      const fallbackName=b.name.replace("compat/mc-","Minecraft ").replaceAll("-"," ");
      const d=info[b.name]||{kind:"Compatibility",description:"Отдельная линия совместимости. Сверяй целевую версию и требования Java с README этой ветки.",target:fallbackName,java:"Проверь README и CI",scope:"Перед установкой открой README ветки и проверь актуальный результат сборки."};
      const build=builds[b.name],artifact=build&&build.artifact,sha=b.commit?.sha||"",path=b.name.split("/").map(encodeURIComponent).join("/");
      const targetId=b.name==="main"?"build-main":"build-"+b.name.replace(/[^a-z0-9]+/gi,"-").toLowerCase();
      const status=artifact?'<span class="branch-status is-ready">Есть успешный артефакт · #'+esc(build.run_number)+'</span>':build?'<span class="branch-status">Успешная сборка без доступного JAR</span>':'<span class="branch-status">Нет опубликованного артефакта</span>';
      return '<article class="branch-card '+(b.name==="main"?"branch-card-primary":"")+'"><div class="branch-card-top"><span class="pill">'+(b.name==="main"?"MAIN":esc(d.kind.toUpperCase()))+'</span>'+status+'</div><h3>'+esc(b.name)+'</h3><p>'+esc(d.description)+'</p><div class="branch-facts"><span><small>ЦЕЛЕВАЯ ВЕРСИЯ</small><b>'+esc(d.target)+'</b></span><span><small>JAVA / BYTECODE</small><b>'+esc(d.java)+'</b></span></div><p class="branch-scope">'+esc(d.scope)+'</p><div class="branch-card-meta">'+(sha?'<a href="'+GH+'/commit/'+esc(sha)+'" target="_blank" rel="noreferrer">Последний коммит '+sh(sha)+' ↗</a>':'<span>SHA коммита недоступен</span>')+(build?'<a href="'+esc(build.html_url)+'" target="_blank" rel="noreferrer">CI #'+esc(build.run_number)+' · '+dt(build.created_at)+' ↗</a>':'')+'</div><div class="branch-card-actions"><a class="btn '+(artifact?"primary":"")+'" href="./download.html#'+targetId+'">'+(artifact?"Открыть загрузку":"Проверить сборки")+' →</a><a class="btn" href="'+GH+'/tree/'+path+'" target="_blank" rel="noreferrer">Исходники ↗</a></div></article>';
    };
    const main=ordered.filter(b=>b.name==="main"),compat=ordered.filter(b=>b.name.startsWith("compat/"));
    $("#branch-list").outerHTML='<div class="branch-directory"><section class="compat-explainer"><div class="compat-explainer-copy"><span class="eyebrow">WHAT DOES COMPAT MEAN?</span><h2>Что такое <span class="gradient">compat</span>?</h2><p><b>Compat</b> — сокращение от <i>compatibility</i>, «совместимость». В KSL это отдельная ветка исходного кода, настроенная под поколение Minecraft, Bukkit/Paper API и целевую версию Java.</p><p>Разные поколения сервера требуют разные Java и API. Поэтому один JAR нельзя автоматически считать подходящим для всех версий: для старых серверов KSL использует отдельные зависимости, настройки компиляции и адаптации.</p></div><div class="compat-glossary"><div><b>LTS</b><span>Long-Term Support — линия долгосрочной поддержки с приоритетом стабильности.</span></div><div><b>Java runtime</b><span>Версия Java, на которой запускается сервер и плагин.</span></div><div><b>Bytecode</b><span>Версия JVM-инструкций внутри классов JAR. Она задаёт нижнюю границу JVM-совместимости, но не заменяет требования Minecraft.</span></div></div></section><section class="branch-group"><div class="branch-group-heading"><div><span class="eyebrow">DEFAULT LINE</span><h2>Основная разработка</h2><p>Главная линия KSL для актуальной целевой платформы.</p></div></div><div class="branch-main-grid">'+(main.length?main.map(card).join(""):'<div class="empty">Основная ветка не найдена в снимке репозитория.</div>')+'</div></section><section class="branch-group"><div class="branch-group-heading"><div><span class="eyebrow">MINECRAFT COMPATIBILITY</span><h2>Ветки совместимости</h2><p>Каждая линия имеет собственную сборку. Выбирай её по серверу и Java, а не только по номеру Minecraft.</p></div></div><div class="branch-compat-grid">'+(compat.length?compat.map(card).join(""):'<div class="empty">Постоянные ветки совместимости пока не найдены.</div>')+'</div></section><section class="compat-verification"><span class="eyebrow">HOW CI VERIFIES BUILDS</span><h2>Что означает успешная проверка?</h2><div class="compat-verification-grid"><article><b>01 · Quality и тесты</b><p>Проверяются проектные правила, компиляция и автоматические тесты.</p></article><article><b>02 · JAR и bytecode</b><p>Собранный JAR проверяется на состав и целевую версию JVM bytecode.</p></article><article><b>03 · Runtime smoke test</b><p>Для legacy-линий CI дополнительно запускает тестовый сервер на конкретной базовой версии Paper. Это не обещание проверки каждого патча Minecraft.</p></article></div></section><div class="branch-help"><div><b>Как выбрать ветку?</b><p>Сначала узнай точную версию Minecraft/Paper и Java сервера. Затем выбери подходящий диапазон и проверь дату успешной сборки. Если для ветки нет свежего JAR, не используй старый артефакт как подтверждение текущего состояния.</p></div><a class="btn" href="./download.html">Перейти к загрузкам →</a></div><p class="branch-footnote">Данные о ветках и последних успешных CI-артефактах обновляются при публикации сайта. Успешная сборка подтверждает только те проверки, которые реально включены в workflow.</p></div>';
  }catch(e){$("#branch-list").innerHTML='Не удалось загрузить данные сайта. '+ext(GH+"/branches","Открыть список веток на GitHub")}
}
async function download(){
  shell("DOWNLOAD CENTER",'Центр загрузок <span class="gradient">KSL</span>',"Стабильный релиз, отдельные compatibility-сборки и инструменты разработчика — с понятными требованиями и контрольными суммами.",'<div id="download-content" class="loading">Загружаем каталог релизов и сборок…</div>');
  try{
    await get("");
    const release=SITE_DATA.release,builds=SITE_DATA.builds||{},ide=SITE_DATA.ide_plugin;
    const branchMeta={
      "main":{title:"Основная ветка",target:"Paper 1.21.1",java:"Java 21",description:"Основная линия разработки KSL.",order:0},
      "compat/mc-lts":{title:"Paper 1.21 LTS",target:"Paper 1.21.1 и 1.21.11",java:"Java 21",description:"Отдельная линия долгосрочной поддержки.",order:1},
      "compat/mc-1.16.5-1.21":{title:"Minecraft 1.16.5–1.21",target:"Paper 1.16.5–1.21.x",java:"Java 16+ · bytecode 16",description:"Старший API baseline; Java сервера зависит от версии Minecraft.",order:2},
      "compat/mc-1.18-plus":{title:"Minecraft 1.18+",target:"Paper 1.18.2+",java:"Java 17+ · bytecode 17",description:"Линия для Paper 1.18.2 и более новых серверов в пределах API-совместимости.",order:3},
      "compat/mc-26.4-plus-java25":{title:"Minecraft 26.4+",target:"Paper 26.4.1+",java:"Java 25 · bytecode 25",description:"Современная линия под Java 25.",order:4},
      "compat/mc-1.12.2-1.16.4-java11":{title:"Minecraft 1.12.2–1.16.4",target:"Paper 1.12.2–1.16.4",java:"Java 11 · bytecode 11",description:"Legacy-линия с runtime smoke test на Paper 1.12.2.",order:5},
      "compat/mc-1.8-1.11-java8":{title:"Minecraft 1.8–1.11",target:"Paper 1.8–1.11",java:"Java 8 · bytecode 8",description:"Старая Bukkit/Paper API-линия; runtime smoke test на Paper 1.8.8.",order:6}
    };
    const branchNames=(SITE_DATA.branches||[]).map(b=>b.name).filter(n=>n==="main"||n.startsWith("compat/")).sort((a,b)=>(branchMeta[a]?.order??99)-(branchMeta[b]?.order??99));
    const formatSize=n=>Number.isFinite(Number(n))&&Number(n)>0?(Number(n)/1048576).toFixed(1)+" MB":"—";
    const releaseAssets=(release?.assets||[]).filter(a=>/\.jar$/i.test(a.name)&&!/(sources|javadoc|test-fixtures)/i.test(a.name)).sort((a,b)=>{
      const rank=n=>(/compat|java8|java11|1\.8|1\.12/i.test(n)?2:0)+(/fat/i.test(n)?1:0);
      return rank(a.name)-rank(b.name)||a.name.localeCompare(b.name);
    });
    const targetForAsset=a=>{
      const n=a.name.toLowerCase();
      if(n.includes("java8")||n.includes("1.8"))return {label:"Paper 1.8–1.11",detail:"Java 8 · bytecode 8"};
      if(n.includes("java11")||n.includes("1.12"))return {label:"Paper 1.12.2–1.16.4",detail:"Java 11 · bytecode 11"};
      if(n.includes("26.4")||n.includes("java25"))return {label:"Paper 26.4.1+",detail:"Java 25 · bytecode 25"};
      if(n.includes("1.18-plus"))return {label:"Paper 1.18.2+",detail:"Java 17+ · bytecode 17"};
      if(n.includes("1.16.5-1.21"))return {label:"Paper 1.16.5–1.21.x",detail:"Java 16+ · bytecode 16; newer Minecraft releases may require newer Java"};
      if(n.includes("lts"))return {label:"Paper 1.21 LTS",detail:"Java 21 · Paper 1.21.1 and 1.21.11"};
      return {label:"Paper 1.21.1",detail:"Java 21 · основной профиль KSL"};
    };
    const checksumFor=a=>(release?.assets||[]).find(x=>x.name===a.name+".sha256");
    const stable=release&&releaseAssets.length?(()=>{
      const first=releaseAssets[0],target=targetForAsset(first),checksum=checksumFor(first);
      const options=releaseAssets.map((a,i)=>'<option value="'+i+'">'+esc(targetForAsset(a).label)+' · '+esc(a.name)+'</option>').join("");
      return '<article class="release-panel"><div class="release-panel-copy"><span class="pill pill-stable">STABLE RELEASE</span><div class="release-version">'+esc(release.tag_name||release.name||"Stable")+'</div><h3>KotlinScriptLoader</h3><p>Последняя опубликованная стабильная версия. Для обычного сервера выбирай этот релиз, а не временный CI-артефакт.</p><div class="release-meta"><span>Опубликован '+dt(release.published_at)+'</span><span>'+releaseAssets.length+' JAR</span></div><a class="card-link" href="'+esc(release.html_url||GH+"/releases")+'" target="_blank" rel="noreferrer">Описание релиза и полный changelog ↗</a></div><div class="release-panel-download"><label for="release-variant">Сборка под твой сервер</label><select class="download-version-select" id="release-variant">'+options+'</select><div class="release-target" id="release-target"><b>'+esc(target.label)+'</b><span>'+esc(target.detail)+'</span></div><div class="release-size" id="release-size">'+formatSize(first.size)+'</div><a class="btn primary download-main-button" id="release-download" href="'+esc(first.browser_download_url)+'">↓ Скачать JAR</a><a class="checksum-action" id="release-checksum" '+(checksum?'href="'+esc(checksum.browser_download_url)+'"':'hidden')+' target="_blank" rel="noreferrer">Проверить SHA-256 ↗</a><code class="release-filename" id="release-filename">'+esc(first.name)+'</code></div></article>';
    })():'<article class="release-panel release-empty"><div><span class="pill">STABLE RELEASE</span><h3>Опубликованный JAR не найден</h3><p>Проверь официальный список релизов. Версия 1.2.2 пока остаётся development-линией и не считается стабильным релизом.</p><a class="btn" href="'+GH+'/releases">Открыть GitHub Releases ↗</a></div></article>';
    const buildCard=name=>{
      const meta=branchMeta[name]||{title:name,target:"Проверь README ветки",java:"Смотри CI",description:"Отдельная линия совместимости."};
      const b=builds[name],artifact=b?.artifact;
      if(!b)return '<article class="build-download-card" data-search="'+esc((name+" "+meta.title+" "+meta.target+" "+meta.java).toLowerCase())+'"><div class="build-card-top"><span class="pill">NO BUILD</span><span class="build-branch">CI</span></div><h3>'+esc(meta.title)+'</h3><p>'+esc(meta.description)+'</p><div class="build-target"><b>'+esc(meta.target)+'</b><span>'+esc(meta.java)+'</span></div><div class="build-card-bottom"><span>Успешная сборка не найдена</span><a class="btn" href="'+GH+'/actions">Проверить CI ↗</a></div></article>';
      const jar=artifact?.site_download_url;
      const sha=artifact?.sha256;
      const downloadLink=jar?'<a class="btn primary" href="'+esc(jar)+'">↓ Скачать JAR</a>':'<a class="btn" href="'+esc(b.html_url||GH+"/actions")+'">Открыть сборку ↗</a>';
      const checksum=artifact?.checksum_url?'<a class="checksum-action" href="'+esc(artifact.checksum_url)+'">SHA-256 · '+(sha?esc(sha.slice(0,12))+"…":"проверить")+'</a>':'';
      const state=jar?'<span class="pill pill-ready">READY TO DOWNLOAD</span>':artifact?'<span class="pill">ARTIFACT NOT MIRRORED</span>':'<span class="pill">CI SUCCESS</span>';
      return '<article class="build-download-card" data-search="'+esc((name+" "+meta.title+" "+meta.target+" "+meta.java).toLowerCase())+'"><div class="build-card-top">'+state+'<span class="build-branch">'+esc(name)+'</span></div><h3>'+esc(meta.title)+'</h3><p>'+esc(meta.description)+'</p><div class="build-target"><b>'+esc(meta.target)+'</b><span>'+esc(meta.java)+'</span></div><div class="build-build-meta"><span>Build #'+esc(b.run_number)+'</span><span>'+dt(b.created_at)+'</span><span>Commit '+esc(sh(b.sha))+'</span></div><div class="build-card-bottom">'+downloadLink+'<a class="btn" href="'+esc(b.html_url||GH+"/actions")+'" target="_blank" rel="noreferrer">Лог CI ↗</a></div>'+checksum+'</article>';
    };
    const plugin=ide?.site_download_url?'<article class="ide-download-card"><div class="ide-download-icon">⌘</div><div class="ide-download-copy"><span class="eyebrow">DEVELOPER TOOLING</span><h3>KSL IntelliJ Plugin</h3><p>Подсказки KSL API, preflight-анализ скриптов и диагностика потенциально опасных или блокирующих конструкций.</p><div class="build-build-meta"><span>Version '+esc(ide.version||"1.2.2")+'</span><span>Build #'+esc(ide.run_number)+'</span><span>'+formatSize(ide.size_in_bytes)+'</span></div></div><div class="ide-download-actions"><a class="btn primary" href="'+esc(ide.site_download_url)+'">↓ Скачать ZIP</a>'+(ide.checksum_url?'<a class="checksum-action" href="'+esc(ide.checksum_url)+'">SHA-256 · '+esc((ide.sha256||"").slice(0,12))+'…</a>':'')+'<a class="card-link" href="'+esc(ide.html_url||GH+"/actions")+'" target="_blank" rel="noreferrer">Лог сборки ↗</a></div></article>':'<article class="ide-download-card"><div class="ide-download-copy"><span class="eyebrow">DEVELOPER TOOLING</span><h3>KSL IntelliJ Plugin</h3><p>Сборка IDE-плагина пока не опубликована.</p><a class="btn" href="'+GH+'/actions/workflows/ide-plugin.yml">Открыть workflow ↗</a></div></article>';
    const sourceOptions=branchNames.map(n=>'<option value="'+esc(n)+'">'+esc(n)+'</option>').join("");
    const html='<div class="download-page">'+
      '<section class="download-dev-banner"><span class="pill">DEVELOPMENT LINE</span><div><b>KSL 1.2.2 находится в разработке</b><p>Стабильный релиз 1.2.1 и тестовые сборки 1.2.2 — разные вещи. CI-артефакты предназначены для проверки, а не для обозначения стабильного релиза.</p></div><a class="card-link" href="./changelog.html">Что готовится в 1.2.2 →</a></section>'+
      '<section class="download-layout"><div class="download-main-column"><div class="download-section-heading"><div><span class="eyebrow">01 / STABLE</span><h2>Стабильный релиз</h2><p>Рекомендуемый вариант для обычной установки.</p></div></div>'+stable+'</div><aside class="download-side-note"><span class="eyebrow">BEFORE INSTALL</span><h3>Проверь окружение</h3><ul><li>Точная версия Minecraft и Paper.</li><li>Версия Java, на которой запущен сервер.</li><li>Подходящая compatibility-ветка.</li><li>SHA-256 после загрузки файла.</li></ul><a class="card-link" href="./branches.html">Сравнить ветки →</a></aside></section>'+
      '<section class="download-section"><div class="download-section-heading"><div><span class="eyebrow">02 / COMPATIBILITY BUILDS</span><h2>Сборки по веткам</h2><p>Свежие успешные CI-артефакты, опубликованные отдельно от стабильных релизов.</p></div></div><label class="download-search-label" for="download-filter">Найти сборку по Minecraft, Java или названию ветки</label><input id="download-filter" class="download-filter" type="search" placeholder="Например: 1.18, Java 8, LTS…" autocomplete="off"><div class="build-download-grid" id="build-download-grid">'+branchNames.map(buildCard).join("")+'</div><p class="download-empty" id="download-empty" hidden>По этому запросу сборок не найдено.</p></section>'+
      '<section class="download-section"><div class="download-section-heading"><div><span class="eyebrow">03 / IDE</span><h2>Инструменты разработчика</h2><p>Companion-плагин для IntelliJ IDEA собирается отдельно от серверного JAR.</p></div></div>'+plugin+'<p class="download-install-note">Установка ZIP: IntelliJ IDEA → Settings → Plugins → меню ⚙ → Install Plugin from Disk.</p></section>'+
      '<section class="download-source-panel"><div><span class="eyebrow">04 / SOURCE CODE</span><h2>Исходный код</h2><p>Скачай ZIP выбранной Git-ветки. Это исходники, не готовый серверный JAR.</p></div><div class="download-source-actions"><label for="source-branch">Ветка</label><select id="source-branch" class="download-version-select">'+sourceOptions+'</select><a class="btn" id="source-zip" href="'+GH+'/archive/refs/heads/main.zip">↓ Скачать исходники</a></div></section>'+
      '<div class="download-footer-links">'+ext(GH+"/releases","Стабильные релизы")+' · '+ext(GH+"/actions/workflows/build.yml","CI-сборки KSL")+' · '+ext(GH+"/actions/workflows/ide-plugin.yml","Сборки IntelliJ-плагина")+' · '+ext(GH+"/branches","Все ветки")+'</div></div>';
    $("#download-content").outerHTML=html;
    const variant=$("#release-variant");
    if(variant)variant.addEventListener("change",event=>{
      const asset=releaseAssets[Number(event.target.value)];
      if(!asset)return;
      const checksum=checksumFor(asset),target=targetForAsset(asset);
      $("#release-download").href=asset.browser_download_url;
      $("#release-size").textContent=formatSize(asset.size);
      $("#release-filename").textContent=asset.name;
      $("#release-target").innerHTML='<b>'+esc(target.label)+'</b><span>'+esc(target.detail)+'</span>';
      const link=$("#release-checksum");
      if(checksum){link.href=checksum.browser_download_url;link.hidden=false}else{link.removeAttribute("href");link.hidden=true}
    });
    const filter=$("#download-filter"),cards=Array.from(document.querySelectorAll(".build-download-card")),empty=$("#download-empty");
    filter?.addEventListener("input",()=>{
      const query=filter.value.trim().toLowerCase();
      let visible=0;
      cards.forEach(card=>{const show=!query||card.dataset.search.includes(query);card.hidden=!show;if(show)visible++});
      empty.hidden=visible!==0;
    });
    const source=$("#source-branch"),zip=$("#source-zip");
    source?.addEventListener("change",()=>{zip.href=GH+"/archive/refs/heads/"+source.value+".zip"});
    if(location.hash){const target=document.querySelector(location.hash);if(target)setTimeout(()=>target.scrollIntoView({behavior:"smooth",block:"center"}),80)}
  }catch(error){
    $("#download-content").innerHTML='<div class="download-error"><b>Не удалось загрузить каталог.</b><p>'+esc(error.message)+'</p>'+ext(GH+"/actions","Открыть GitHub Actions")+'</div>';
  }
}
async function development(){
  const body = `
    <div class="ide-intro">
      <div class="ide-intro-copy">
        <span class="eyebrow">KSL DEVELOPER WORKFLOW</span>
        <h2>Инструменты для комфортной разработки</h2>
        <p>Выбирай среду под задачу: полноценная IDE для Kotlin-аддонов или лёгкий редактор для скриптов и конфигурации.</p>
      </div>
      <aside class="ide-intro-note">
        <span class="ide-note-label">НАШ ВЫБОР</span>
        <b>IntelliJ IDEA + KSL Plugin</b>
        <p>Самый полный набор для Kotlin: навигация, Gradle, диагностика и предварительная проверка скриптов.</p>
      </aside>
    </div>

    <div class="ide-tool-grid">
      <article class="ide-tool-card ide-tool-primary">
        <div class="ide-tool-top">
          <img src="./assets/ide-intellij.svg" alt="Логотип IntelliJ IDEA" width="52" height="52">
          <span class="pill">РЕКОМЕНДУЕМ</span>
        </div>
        <div class="ide-tool-heading"><span class="eyebrow">ПОЛНОЦЕННАЯ IDE</span><h2>IntelliJ IDEA</h2></div>
        <p>Основная среда для разработки Kotlin-аддонов и Java-плагинов. Даёт инструменты для работы со всем проектом, а не только с отдельным файлом.</p>
        <ul>
          <li>Поддержка Kotlin, Java и Gradle.</li>
          <li>Навигация, рефакторинг, анализ типов и отладка.</li>
          <li>KSL IntelliJ Plugin: подсказки API, диагностика и локальный Preflight.</li>
          <li>Можно подключить точные версии KSL, Paper и API зависимостей.</li>
        </ul>
        <div class="ide-tool-tags"><span>Kotlin</span><span>Gradle</span><span>KSL Plugin</span></div>
        <div class="ide-tool-actions">
          <a class="btn primary" href="https://www.jetbrains.com/idea/download/" target="_blank" rel="noopener noreferrer">Скачать IntelliJ IDEA ↗</a>
          <a class="btn" href="./download.html#ide-plugin">Плагин KSL</a>
        </div>
      </article>

      <article class="ide-tool-card ide-tool-light">
        <div class="ide-tool-top">
          <img src="./assets/ide-vscode.svg" alt="Логотип Visual Studio Code" width="52" height="52">
          <span class="pill">ЛЁГКАЯ АЛЬТЕРНАТИВА</span>
        </div>
        <div class="ide-tool-heading"><span class="eyebrow">РЕДАКТОР С РАСШИРЕНИЯМИ</span><h2>Visual Studio Code</h2></div>
        <p>Универсальный редактор для небольших проектов, KSL-скриптов и конфигурации. Kotlin-возможности зависят от расширений и настроенного classpath.</p>
        <ul>
          <li>Удобен для .kts, YAML, JSON и Markdown.</li>
          <li>Быстрый запуск и гибкая настройка.</li>
          <li>Поддержка Kotlin предоставляется расширениями.</li>
          <li>Официальный KSL IntelliJ Plugin здесь не работает.</li>
        </ul>
        <div class="ide-tool-tags"><span>Лёгкий редактор</span><span>Расширения</span><span>Конфигурация</span></div>
        <div class="ide-tool-actions">
          <a class="btn" href="https://code.visualstudio.com/Download" target="_blank" rel="noopener noreferrer">Скачать VS Code ↗</a>
        </div>
      </article>
    </div>

    <section class="ide-workflow">
      <div class="home-section-heading">
        <span class="eyebrow">ADDON DEVELOPMENT</span>
        <h2>Подготовка проекта: четыре шага</h2>
        <p>Главное правило — IDE и сервер должны использовать совместимые версии API.</p>
      </div>
      <div class="ide-workflow-steps">
        <article><span>01</span><h3>Создай Gradle-проект</h3><p>Выбери Kotlin/JVM и Java toolchain, подходящие целевой версии KSL и сервера.</p></article>
        <article><span>02</span><h3>Подключи API</h3><p>Добавь KSL и Paper как compileOnly. Подключай API сторонних плагинов только при необходимости.</p></article>
        <article><span>03</span><h3>Сверь версии</h3><p>Проверь classpath и версии зависимостей. Иначе подсказки IDE могут отличаться от окружения сервера.</p></article>
        <article><span>04</span><h3>Проверь аддон</h3><p>Запусти KSL Preflight, собери проект и проверь его на тестовом сервере. Preflight не заменяет компиляцию.</p></article>
      </div>
      <div class="actions">
        <a class="btn primary" href="${GH}/tree/main/ide/templates/addon-starter">Addon Starter Kit ↗</a>
        <a class="btn" href="${GH}/blob/main/docs/09-api-reference.md">KSL API Reference ↗</a>
        <a class="btn" href="./download.html#ide-plugin">Скачать KSL Plugin →</a>
      </div>
    </section>
    <div class="notice"><b>Совместимость:</b> KSL IntelliJ Plugin предназначен для IntelliJ IDEA. В VS Code он не устанавливается. Для корректной диагностики Kotlin-проекта настрой Gradle и зависимости.</div>`;
  shell("DEVELOPER TOOLS",'Среда <span class="gradient">разработки</span>',"Выбери удобный инструмент для Kotlin-аддонов, серверных .kts-скриптов и конфигурации KSL.",body);
}
async function docs(){
  const entries=[
    {kind:"BOOK I",title:"Разработка скриптов",desc:"Kotlin и .kts, события, команды, scheduler, lifecycle, STD, GUI, предметы, звук, частицы, мобы, Mixins и диагностика.",file:"01-scripts.md",tags:"kotlin script events commands scheduler lifecycle std gui items sound particles mobs mixins logging"},
    {kind:"BOOK II",title:"Аддоны и библиотеки",desc:"Gradle, KSLAPI, KSLAddonScope, сервисы, hooks, context extensions, Java/Kotlin interop, strict sandbox, IntelliJ и надёжность.",file:"02-addons.md",tags:"addon plugin gradle java api services hooks sandbox ide"},
    {kind:"BOOK III",title:"Данные и базы данных",desc:"JDBC, SQLite, MySQL/MariaDB, PostgreSQL, experimental PostEmberDB client, Accounts, транзакции, YAML/TOML/JSON, CSV, NBT и schematics.",file:"03-data-and-databases.md",tags:"database sql sqlite mysql postgresql postember accounts yaml toml json csv nbt schem"},
    {kind:"BOOK IV",title:"Практикум",desc:"Сквозные примеры команд, игровых механик, инвентаря, SQL, Accounts, Automation, PostEmberDB и production-проверки.",file:"04-cookbook.md",tags:"cookbook examples recipes gui inventory automation"}
  ];
  const cards=entries.map((x,i)=>'<a class="docs-card" data-search="'+esc((x.title+" "+x.desc+" "+x.tags+" "+x.kind).toLowerCase())+'" href="'+GH+'/blob/main/docs/'+x.file+'"><span class="docs-card-top"><span class="pill">'+x.kind+'</span><span class="docs-card-number">0'+(i+1)+'</span></span><h3>'+esc(x.title)+'</h3><p>'+esc(x.desc)+'</p><span class="docs-card-open">Открыть книгу <b>→</b></span></a>').join("");
  shell("FOUR BOOK LIBRARY",'Четыре книги. <span class="gradient">Весь KSL.</span>',"Полная документация собрана в четырёх последовательных книгах. Больше никаких разрозненных API-справочников: главы и примеры находятся в одном месте.",'<section class="docs-overview"><div><span class="eyebrow">ONE DOCUMENTATION SYSTEM</span><h2>От первого .kts до собственной библиотеки.</h2><p>Книги разделены по задачам: скрипты, разработка расширений, данные и готовые рецепты. Все главы также доступны в офлайн-читалке.</p></div><div class="docs-overview-count"><strong>04</strong><span>полные книги</span><small>runtime · addons · data · operations</small></div></section><div class="docs-toolbar"><label class="docs-search"><span>⌕</span><input id="docs-search" type="search" placeholder="Поиск: SQL, NBT, Automation, KSLAPI…" autocomplete="off"><kbd>/</kbd></label></div><div class="docs-results-line"><span id="docs-result-count">Показаны все 4 книги</span><button id="docs-reset" type="button">Сбросить поиск</button></div><div class="docs-grid" id="docs-grid">'+cards+'</div><section class="docs-footer-panel"><div><span class="eyebrow">READ ONLINE OR OFFLINE</span><h2>Одна библиотека для сайта и компьютера.</h2><p>Офлайн-читалка содержит те же Markdown-источники, поиск по главам, оглавление, копирование кода и печать.</p></div><div class="actions"><a class="btn primary" href="./library/">Открыть библиотеку ↗</a><a class="btn" href="'+GH+'/tree/main/docs">Исходные Markdown ↗</a></div></section>');
  const input=$("#docs-search"),empty=$("#docs-empty"),count=$("#docs-result-count"),reset=$("#docs-reset"),cardsEls=[...$("#docs-grid").querySelectorAll(".docs-card")];
  const apply=()=>{const q=input.value.trim().toLowerCase();let visible=0;cardsEls.forEach(card=>{const show=!q||card.dataset.search.includes(q);card.hidden=!show;if(show)visible++;});count.textContent="Найдено: "+visible+" из 4";};
  input.addEventListener("input",apply);reset.addEventListener("click",()=>{input.value="";apply();input.focus();});
  document.addEventListener("keydown",e=>{if(e.key==="/"&&!e.ctrlKey&&!e.metaKey&&!e.altKey&&!/input|textarea/i.test(document.activeElement?.tagName||"")){e.preventDefault();input.focus();}if(e.key==="Escape"&&document.activeElement===input){input.value="";apply();input.blur();}});
}
async function source(){
shell("SOURCE CODE",'Обозреватель <span class="gradient">исходников</span>',"Выбирай ветку, открывай папки и переходи к отдельным файлам. Дерево обновляется при публикации сайта.",'<div id="source-browser" class="loading">Загружаем дерево исходников…</div>');
try{
  const data=await loadStatic("source-tree.json");
  const branches=Object.keys(data.branches||{});
  if(!branches.length)throw Error("В снимке нет веток");
  const holder=$("#source-browser");
  holder.innerHTML='<div class="source-explorer"><div class="source-toolbar"><label class="history-field"><span>Ветка</span><select class="select" id="source-branch">'+branches.map(function(b){return '<option value="'+esc(b)+'">'+esc(b)+'</option>'}).join("")+'</select></label><label class="history-field source-search"><span>Поиск по файлам</span><input class="history-input" id="source-search" type="search" placeholder="Например, KSLWorkScheduler.kt"></label><a class="btn" id="source-open-branch" href="'+GH+'/tree/'+encodeURI(branches[0])+'" target="_blank" rel="noreferrer">Открыть на GitHub ↗</a></div><div class="source-meta" id="source-meta"></div><nav class="source-breadcrumb" id="source-breadcrumb" aria-label="Путь к папке"></nav><div class="source-list" id="source-list"></div><p class="source-footnote" id="source-footnote"></p></div>';
  const branchSelect=$("#source-branch"),search=$("#source-search"),meta=$("#source-meta"),breadcrumb=$("#source-breadcrumb"),list=$("#source-list"),foot=$("#source-footnote"),openBranch=$("#source-open-branch");
  const params=new URLSearchParams(location.search);
  const requested=params.get("branch");
  if(requested&&branches.includes(requested))branchSelect.value=requested;
  let currentPath="";
  function sizeLabel(n){
    if(!n)return "";
    if(n<1024)return n+" B";
    if(n<1048576)return (n/1024).toFixed(1)+" KB";
    return (n/1048576).toFixed(1)+" MB";
  }
  function branchPath(branch){return branch.split("/").map(encodeURIComponent).join("/")}
  function render(){
    const branch=branchSelect.value;
    const branchData=data.branches[branch]||{entries:[],truncated:false};
    const entries=branchData.entries||[];
    const query=search.value.trim().toLowerCase();
    openBranch.href=GH+"/tree/"+branchPath(branch)+(currentPath?"/"+currentPath.split("/").map(encodeURIComponent).join("/"):"");
    const base=GH+"/tree/"+branchPath(branch);
    meta.innerHTML='<span><b>'+esc(branch)+'</b></span><span>'+entries.filter(function(x){return x.type==="blob"}).length+' файлов</span><span>'+entries.filter(function(x){return x.type==="tree"}).length+' папок в дереве</span>';
    const parts=currentPath?currentPath.split("/").filter(Boolean):[];
    let crumbs='<button type="button" data-breadcrumb="">⌂ Корень</button>';
    let prefix="";
    parts.forEach(function(part){
      prefix=prefix?prefix+"/"+part:part;
      crumbs+='<span class="crumb-separator">/</span><button type="button" data-breadcrumb="'+esc(prefix)+'">'+esc(part)+'</button>';
    });
    breadcrumb.innerHTML=crumbs;
    if(query){
      const matches=entries.filter(function(item){return item.type==="blob"&&item.path.toLowerCase().includes(query)}).slice(0,150);
      list.innerHTML=matches.length?matches.map(function(item){
        const path=item.path.split("/").map(encodeURIComponent).join("/");
        const href=base+"/"+path;
        const raw="https://raw.githubusercontent.com/"+O+"/"+R+"/"+branchPath(branch)+"/"+path;
        return '<article class="source-row"><div class="source-row-main"><span class="source-file-icon">FILE</span><div><a class="source-file-name" href="'+href+'" target="_blank" rel="noreferrer">'+esc(item.path)+'</a><small>'+sizeLabel(item.size)+'</small></div></div><div class="source-row-actions"><a href="'+href+'" target="_blank" rel="noreferrer">Просмотр ↗</a><a href="'+raw+'" target="_blank" rel="noreferrer">Raw ↗</a></div></article>';
      }).join(""):'<div class="empty">Файлы по этому запросу не найдены.</div>';
      foot.textContent=matches.length>0?"Показаны совпадения по всему дереву выбранной ветки.":"Попробуй другое название или часть пути.";
      return;
    }
    const prefixPath=currentPath?currentPath+"/":"";
    const folders=new Map(),directFiles=[];
    entries.forEach(function(item){
      if(!item.path.startsWith(prefixPath))return;
      const rest=item.path.slice(prefixPath.length);
      if(!rest)return;
      const slash=rest.indexOf("/");
      if(slash>=0){
        const name=rest.slice(0,slash);
        folders.set(name,prefixPath+name);
      }else if(item.type==="tree"){
        folders.set(rest,item.path);
      }else{
        directFiles.push(item);
      }
    });
    const folderRows=Array.from(folders.entries()).sort(function(a,b){return a[0].localeCompare(b[0])}).map(function(entry){
      return '<button type="button" class="source-row source-folder" data-open-path="'+esc(entry[1])+'"><span class="source-row-main"><span class="source-folder-icon">DIR</span><span class="source-file-name">'+esc(entry[0])+'/</span></span><span class="source-row-hint">Открыть папку →</span></button>';
    });
    directFiles.sort(function(a,b){return a.path.localeCompare(b.path)});
    const fileRows=directFiles.map(function(item){
      const path=item.path.split("/").map(encodeURIComponent).join("/");
      const href=base+"/"+path;
      const raw="https://raw.githubusercontent.com/"+O+"/"+R+"/"+branchPath(branch)+"/"+path;
      return '<article class="source-row"><div class="source-row-main"><span class="source-file-icon">FILE</span><div><a class="source-file-name" href="'+href+'" target="_blank" rel="noreferrer">'+esc(item.path.split("/").pop())+'</a><small>'+sizeLabel(item.size)+'</small></div></div><div class="source-row-actions"><a href="'+href+'" target="_blank" rel="noreferrer">Просмотр ↗</a><a href="'+raw+'" target="_blank" rel="noreferrer">Raw ↗</a></div></article>';
    });
    const rows=folderRows.concat(fileRows);
    list.innerHTML=rows.length?rows.join(""):'<div class="empty">В этой папке нет файлов.</div>';
    foot.textContent=(branchData.truncated?"GitHub вернул неполное дерево; часть файлов может быть не показана. ":"")+(currentPath?"Текущая папка: "+currentPath:"Корень репозитория · выбери папку или файл.");
  }
  list.addEventListener("click",function(event){
    const button=event.target.closest("[data-open-path]");
    if(button){currentPath=button.getAttribute("data-open-path")||"";render()}
  });
  breadcrumb.addEventListener("click",function(event){
    const button=event.target.closest("[data-breadcrumb]");
    if(button){currentPath=button.getAttribute("data-breadcrumb")||"";search.value="";render()}
  });
  branchSelect.addEventListener("change",function(){currentPath="";search.value="";render()});
  search.addEventListener("input",render);
  render();
}catch(e){
  $("#source-browser").innerHTML='<p class="error">Не удалось загрузить дерево исходников. '+ext(GH+"/tree/main","Открыть репозиторий на GitHub")+'</p>';
}
}
async function changelog(){
shell("CHANGELOG",'История <span class="gradient">изменений</span>',"Ищи коммиты по веткам и датам, сравнивай добавленные и удалённые строки.",'<div id="changelog-app" class="loading">Готовим историю коммитов…</div>');
try{
  const data=await loadStatic("history.json");
  const branches=Object.keys(data.branches||{});
  if(!branches.length)throw Error("В снимке нет истории веток");
  const root=$("#changelog-app");
  root.innerHTML='<div class="changelog"><div class="history-filters"><label class="history-field"><span>Ветка</span><select class="select" id="history-branch">'+branches.map(function(b){return '<option value="'+esc(b)+'">'+esc(b)+'</option>'}).join("")+'</select></label><label class="history-field"><span>С даты</span><input class="history-input" id="history-from" type="date"></label><label class="history-field"><span>По дату</span><input class="history-input" id="history-to" type="date"></label><label class="history-field history-search"><span>Поиск по коммиту или автору</span><input class="history-input" id="history-query" type="search" placeholder="Сообщение, автор или SHA"></label><label class="history-field"><span>На странице</span><select class="select" id="history-limit"><option value="10">10</option><option value="20">20</option><option value="40">40</option></select></label><button type="button" class="btn history-reset" id="history-reset">Сбросить фильтры</button></div><div class="history-summary" id="history-summary"></div><div class="history-result-line" id="history-result-line"></div><div class="history-commits list" id="history-commits"></div><div class="history-pagination" id="history-pagination"></div><p class="history-footnote">В снимке сайта хранится до '+esc(data.limit_per_branch||40)+' последних коммитов каждой ветки. Для более старой истории открой полный список на GitHub.</p><div class="actions"><a class="btn" id="history-github-link" href="'+GH+'/commits/main" target="_blank" rel="noreferrer">Полная история на GitHub ↗</a></div></div>';
  const branch=$("#history-branch"),from=$("#history-from"),to=$("#history-to"),query=$("#history-query"),limit=$("#history-limit"),summary=$("#history-summary"),resultLine=$("#history-result-line"),commits=$("#history-commits"),pagination=$("#history-pagination"),github=$("#history-github-link");
  const params=new URLSearchParams(location.search);
  const requested=params.get("branch");
  if(requested&&branches.includes(requested))branch.value=requested;
  let page=1;
  function render(){
    const branchName=branch.value;
    const phrase=query.value.trim().toLowerCase();
    const start=from.value,end=to.value;
    let filtered=(data.branches[branchName]||[]).filter(function(c){
      const day=(c.date||"").slice(0,10);
      if(start&&day<start)return false;
      if(end&&day>end)return false;
      if(phrase&&!(String(c.message||"")+" "+String(c.author_name||"")+" "+String(c.author_login||"")+" "+String(c.sha||"")).toLowerCase().includes(phrase))return false;
      return true;
    });
    filtered.sort(function(a,b){return String(b.date||"").localeCompare(String(a.date||""))});
    const known=filtered.filter(function(c){return Number.isFinite(c.additions)&&Number.isFinite(c.deletions)});
    const added=known.reduce(function(n,c){return n+c.additions},0);
    const removed=known.reduce(function(n,c){return n+c.deletions},0);
    const perPage=Number(limit.value)||10;
    const pages=Math.max(1,Math.ceil(filtered.length/perPage));
    page=Math.min(page,pages);
    const first=(page-1)*perPage;
    const visible=filtered.slice(first,first+perPage);
    summary.innerHTML='<article class="history-stat"><span>Коммитов найдено</span><strong>'+filtered.length+'</strong></article><article class="history-stat"><span>Строк добавлено</span><strong class="diff-add">+'+added.toLocaleString("ru-RU")+'</strong></article><article class="history-stat"><span>Строк удалено</span><strong class="diff-del">−'+removed.toLocaleString("ru-RU")+'</strong></article>';
    resultLine.textContent=filtered.length?'Показаны '+(first+1)+'–'+Math.min(first+perPage,filtered.length)+' из '+filtered.length+' коммитов · статистика строк доступна для '+known.length:'По выбранным фильтрам ничего не найдено.';
    github.href=GH+"/commits/"+branchName;
    if(!visible.length){commits.innerHTML='<div class="empty">Измени фильтры или сбрось их, чтобы увидеть коммиты.</div>'}
    else{
      commits.innerHTML=visible.map(function(c){
        const message=String(c.message||"Без сообщения");
        const title=message.split(/\r?\n/)[0];
        const additions=Number.isFinite(c.additions)?'<span class="diff-add">+'+c.additions.toLocaleString("ru-RU")+'</span>': '<span class="diff-neutral">+—</span>';
        const deletions=Number.isFinite(c.deletions)?'<span class="diff-del">−'+c.deletions.toLocaleString("ru-RU")+'</span>':'<span class="diff-neutral">−—</span>';
        const files=Array.isArray(c.files)?c.files:[];
        const fileList=files.length?'<details class="commit-files"><summary>'+esc(c.changed_files||files.length)+' файлов изменено · показать список</summary><div class="commit-file-list">'+files.map(function(f){return '<div class="commit-file"><code>'+esc(f.filename)+'</code><span class="diff-add">+'+Number(f.additions||0).toLocaleString("ru-RU")+'</span><span class="diff-del">−'+Number(f.deletions||0).toLocaleString("ru-RU")+'</span><span class="file-status">'+esc(f.status||"modified")+'</span></div>'}).join("")+'</div></details>':'<div class="commit-files"><span class="diff-neutral">Список файлов недоступен</span></div>';
        const body=message.includes("\n")?'<details class="commit-message"><summary>Полное сообщение</summary><pre>'+esc(message)+'</pre></details>':'';
        return '<article class="commit-card"><div class="commit-card-top"><span class="commit-branch">'+esc(branchName)+'</span><a class="commit-sha" href="'+esc(c.html_url||GH+"/commit/"+c.sha)+'" target="_blank" rel="noreferrer">'+esc((c.sha||"").slice(0,8))+' ↗</a></div><h3><a href="'+esc(c.html_url||GH+"/commit/"+c.sha)+'" target="_blank" rel="noreferrer">'+esc(title)+'</a></h3><div class="commit-meta"><span>'+esc(c.author_name||c.author_login||"Автор неизвестен")+'</span><span>'+dt(c.date)+'</span><span>'+Number(c.changed_files||files.length||0)+' файлов</span></div><div class="commit-diff">'+additions+deletions+'</div>'+body+fileList+'</article>';
      }).join("");
    }
    pagination.innerHTML='<button type="button" class="btn" id="history-prev" '+(page<=1?'disabled':'')+'>← Назад</button><span>Страница '+page+' из '+pages+'</span><button type="button" class="btn" id="history-next" '+(page>=pages?'disabled':'')+'>Дальше →</button>';
    $("#history-prev").addEventListener("click",function(){if(page>1){page--;render()}});
    $("#history-next").addEventListener("click",function(){if(page<pages){page++;render()}});
  }
  [branch,from,to,query,limit].forEach(function(el){el.addEventListener(el===query?"input":"change",function(){page=1;render()})});
  $("#history-reset").addEventListener("click",function(){from.value="";to.value="";query.value="";limit.value="10";branch.value=branches.includes("main")?"main":branches[0];page=1;render()});
  render();
}catch(e){
  $("#changelog-app").innerHTML='<p class="error">Не удалось загрузить снимок истории. '+ext(GH+"/commits/main","Открыть историю на GitHub")+'</p>';
}
}

const menuButton=$(".menu"),siteNav=$(".site-header nav");
menuButton?.addEventListener("click",()=>{
  const isOpen=siteNav?.classList.toggle("open")??false;
  menuButton.setAttribute("aria-expanded",String(isOpen));
});
siteNav?.querySelectorAll("a").forEach(link=>link.addEventListener("click",()=>{
  siteNav.classList.remove("open");
  menuButton?.setAttribute("aria-expanded","false");
}));let cur=location.pathname.split("/").pop()||"index.html";document.querySelectorAll(".site-header nav a").forEach(a=>{if(a.getAttribute("href")==="./"+cur)a.classList.add("active")});let fn={home,about,branches,download,development,docs,source,changelog}[app?.dataset.page]||home;fn().catch(e=>{app.innerHTML='<div class="container"><h1>Ошибка загрузки</h1><p class="error">'+esc(e.message)+'</p></div>'});
})();