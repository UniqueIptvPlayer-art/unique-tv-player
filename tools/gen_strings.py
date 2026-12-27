# -*- coding: utf-8 -*-
"""Genera util/StringsMore.kt a partir de una tabla compacta y la valida.
Uso (desde la raíz del proyecto):
    python3 tools/gen_strings.py app/src/main/java/com/jyan/nebulatv/util/StringsMore.kt
Orden de columnas: es ¦ en ¦ it ¦ fr ¦ de ¦ pt ¦ ca ¦ ru ¦ ar ¦ zh
Los huecos {0} {1} {2} {3} deben aparecer en TODOS los idiomas.
"""
import re, sys

LANGS = ["en", "it", "fr", "de", "pt", "ca", "ru", "ar", "zh"]

DATA = r"""
ORDEN ¦ SORT ¦ ORDINA ¦ TRI ¦ SORTIERUNG ¦ ORDEM ¦ ORDRE ¦ СОРТИРОВКА ¦ الترتيب ¦ 排序
Orden de lista ¦ List order ¦ Ordine lista ¦ Ordre de la liste ¦ Listenreihenfolge ¦ Ordem da lista ¦ Ordre de la llista ¦ Порядок списка ¦ ترتيب القائمة ¦ 列表顺序
Nombre ¦ Name ¦ Nome ¦ Nom ¦ Name ¦ Nome ¦ Nom ¦ Название ¦ الاسم ¦ 名称
Añadidos ¦ Recently added ¦ Aggiunti ¦ Ajoutés ¦ Hinzugefügt ¦ Adicionados ¦ Afegits ¦ Добавленные ¦ المضافة ¦ 最新添加
Todos los países ¦ All countries ¦ Tutti i paesi ¦ Tous les pays ¦ Alle Länder ¦ Todos os países ¦ Tots els països ¦ Все страны ¦ كل البلدان ¦ 所有国家
Todas las listas ¦ All lists ¦ Tutte le liste ¦ Toutes les listes ¦ Alle Listen ¦ Todas as listas ¦ Totes les llistes ¦ Все списки ¦ كل القوائم ¦ 所有列表
No hay categorías habilitadas.\nEdita la lista en Configuración → Listas → Editor. ¦ No categories enabled.\nEdit the list in Settings → Lists → Editor. ¦ Nessuna categoria abilitata.\nModifica la lista in Impostazioni → Liste → Editor. ¦ Aucune catégorie activée.\nModifiez la liste dans Réglages → Listes → Éditeur. ¦ Keine Kategorien aktiviert.\nBearbeite die Liste unter Einstellungen → Listen → Editor. ¦ Nenhuma categoria ativada.\nEdite a lista em Configurações → Listas → Editor. ¦ No hi ha categories habilitades.\nEdita la llista a Configuració → Llistes → Editor. ¦ Нет включённых категорий.\nОтредактируйте список: Настройки → Списки → Редактор. ¦ لا توجد فئات مفعّلة.\nعدّل القائمة من الإعدادات ← القوائم ← المحرر. ¦ 没有已启用的分类。\n请在 设置 → 列表 → 编辑器 中编辑列表。
Cargando {0}… ¦ Loading {0}… ¦ Caricamento di {0}… ¦ Chargement de {0}… ¦ {0} werden geladen… ¦ Carregando {0}… ¦ Carregant {0}… ¦ Загрузка: {0}… ¦ جارٍ تحميل {0}… ¦ 正在加载{0}…
series ¦ series ¦ serie ¦ séries ¦ Serien ¦ séries ¦ sèries ¦ сериалы ¦ المسلسلات ¦ 剧集
películas ¦ movies ¦ film ¦ films ¦ Filme ¦ filmes ¦ pel·lícules ¦ фильмы ¦ الأفلام ¦ 电影
No se encontró «{0}» en {1}. ¦ “{0}” was not found in {1}. ¦ «{0}» non trovato in {1}. ¦ « {0} » introuvable dans {1}. ¦ „{0}“ wurde in {1} nicht gefunden. ¦ «{0}» não encontrado em {1}. ¦ No s'ha trobat «{0}» a {1}. ¦ «{0}» не найдено в разделе: {1}. ¦ لم يتم العثور على «{0}» في {1}. ¦ 在{1}中未找到“{0}”。
Aún no hay {0} favoritas en este perfil. ¦ No favorite {0} in this profile yet. ¦ Nessun preferito tra {0} in questo profilo. ¦ Aucun favori parmi les {0} dans ce profil. ¦ Noch keine Favoriten bei {0} in diesem Profil. ¦ Ainda não há favoritos em {0} neste perfil. ¦ Encara no hi ha preferits a {0} en aquest perfil. ¦ В избранном этого профиля пока ничего нет ({0}). ¦ لا توجد مفضلة في {0} ضمن هذا الملف بعد. ¦ 此个人资料中还没有收藏的{0}。
Aún no has visto {0} en este perfil. ¦ You haven't watched any {0} in this profile yet. ¦ Non hai ancora guardato {0} in questo profilo. ¦ Vous n'avez pas encore regardé de {0} dans ce profil. ¦ Du hast in diesem Profil noch keine {0} angesehen. ¦ Você ainda não assistiu a {0} neste perfil. ¦ Encara no has vist {0} en aquest perfil. ¦ В этом профиле вы ещё ничего не смотрели ({0}). ¦ لم تشاهد أي {0} في هذا الملف بعد. ¦ 您在此个人资料中还没有观看过{0}。
No hay {0} en esta categoría.\nSi tu lista las incluye, pulsa Actualizar en AJUSTES → Listas. ¦ There are no {0} in this category.\nIf your list includes them, press Update in SETTINGS → Lists. ¦ Non ci sono {0} in questa categoria.\nSe la tua lista li include, premi Aggiorna in IMPOSTAZIONI → Liste. ¦ Aucun contenu de {0} dans cette catégorie.\nSi votre liste en contient, appuyez sur Actualiser dans RÉGLAGES → Listes. ¦ In dieser Kategorie gibt es keine {0}.\nFalls deine Liste welche enthält, drücke unter EINSTELLUNGEN → Listen auf Aktualisieren. ¦ Não há {0} nesta categoria.\nSe a sua lista os inclui, pressione Atualizar em CONFIGURAÇÕES → Listas. ¦ No hi ha {0} en aquesta categoria.\nSi la teva llista en inclou, prem Actualitza a CONFIGURACIÓ → Llistes. ¦ В этой категории нет контента ({0}).\nЕсли он есть в вашем списке, нажмите «Обновить» в НАСТРОЙКИ → Списки. ¦ لا توجد {0} في هذه الفئة.\nإذا كانت قائمتك تتضمنها، اضغط تحديث في الإعدادات ← القوائم. ¦ 此分类中没有{0}。\n如果您的列表包含它们，请在 设置 → 列表 中点击“更新”。
{0} de {1} ¦ {0} of {1} ¦ {0} di {1} ¦ {0} sur {1} ¦ {0} von {1} ¦ {0} de {1} ¦ {0} de {1} ¦ {0} из {1} ¦ {0} من {1} ¦ {0} / {1}
Quitado de Favoritos ¦ Removed from Favorites ¦ Rimosso dai preferiti ¦ Retiré des favoris ¦ Aus Favoriten entfernt ¦ Removido dos favoritos ¦ Tret de preferits ¦ Удалено из избранного ¦ تمت الإزالة من المفضلة ¦ 已取消收藏
Añadido a Favoritos ¦ Added to Favorites ¦ Aggiunto ai preferiti ¦ Ajouté aux favoris ¦ Zu Favoriten hinzugefügt ¦ Adicionado aos favoritos ¦ Afegit a preferits ¦ Добавлено в избранное ¦ تمت الإضافة إلى المفضلة ¦ 已加入收藏
▲ Subir ¦ ▲ Move up ¦ ▲ Su ¦ ▲ Monter ¦ ▲ Nach oben ¦ ▲ Subir ¦ ▲ Puja ¦ ▲ Вверх ¦ ▲ أعلى ¦ ▲ 上移
▼ Bajar ¦ ▼ Move down ¦ ▼ Giù ¦ ▼ Descendre ¦ ▼ Nach unten ¦ ▼ Descer ¦ ▼ Baixa ¦ ▼ Вниз ¦ ▼ أسفل ¦ ▼ 下移
Restaurar orden por defecto ¦ Restore default order ¦ Ripristina ordine predefinito ¦ Rétablir l'ordre par défaut ¦ Standardreihenfolge wiederherstellen ¦ Restaurar ordem padrão ¦ Restaura l'ordre per defecte ¦ Вернуть порядок по умолчанию ¦ استعادة الترتيب الافتراضي ¦ 恢复默认顺序
Reproducir con reproductor externo ¦ Play with external player ¦ Riproduci con player esterno ¦ Lire avec un lecteur externe ¦ Mit externem Player abspielen ¦ Reproduzir com player externo ¦ Reprodueix amb reproductor extern ¦ Воспроизвести во внешнем плеере ¦ التشغيل بمشغّل خارجي ¦ 使用外部播放器播放
Este elemento no tiene una URL reproducible ¦ This item has no playable URL ¦ Questo elemento non ha un URL riproducibile ¦ Cet élément n'a pas d'URL lisible ¦ Dieses Element hat keine abspielbare URL ¦ Este item não tem uma URL reproduzível ¦ Aquest element no té cap URL reproduïble ¦ У этого элемента нет воспроизводимой ссылки ¦ لا يحتوي هذا العنصر على رابط قابل للتشغيل ¦ 此项目没有可播放的 URL
Orden de las categorías ¦ Category order ¦ Ordine delle categorie ¦ Ordre des catégories ¦ Reihenfolge der Kategorien ¦ Ordem das categorias ¦ Ordre de les categories ¦ Порядок категорий ¦ ترتيب الفئات ¦ 分类顺序
▲ Subir categoría ¦ ▲ Move category up ¦ ▲ Sposta categoria su ¦ ▲ Monter la catégorie ¦ ▲ Kategorie nach oben ¦ ▲ Subir categoria ¦ ▲ Puja la categoria ¦ ▲ Категорию вверх ¦ ▲ نقل الفئة لأعلى ¦ ▲ 分类上移
▼ Bajar categoría ¦ ▼ Move category down ¦ ▼ Sposta categoria giù ¦ ▼ Descendre la catégorie ¦ ▼ Kategorie nach unten ¦ ▼ Descer categoria ¦ ▼ Baixa la categoria ¦ ▼ Категорию вниз ¦ ▼ نقل الفئة لأسفل ¦ ▼ 分类下移
No se pudieron cargar los episodios: {0} ¦ Could not load episodes: {0} ¦ Impossibile caricare gli episodi: {0} ¦ Impossible de charger les épisodes : {0} ¦ Episoden konnten nicht geladen werden: {0} ¦ Não foi possível carregar os episódios: {0} ¦ No s'han pogut carregar els episodis: {0} ¦ Не удалось загрузить эпизоды: {0} ¦ تعذّر تحميل الحلقات: {0} ¦ 无法加载剧集：{0}
Director: {0} ¦ Director: {0} ¦ Regia: {0} ¦ Réalisateur : {0} ¦ Regie: {0} ¦ Diretor: {0} ¦ Director: {0} ¦ Режиссёр: {0} ¦ المخرج: {0} ¦ 导演：{0}
Reparto: {0} ¦ Cast: {0} ¦ Cast: {0} ¦ Distribution : {0} ¦ Besetzung: {0} ¦ Elenco: {0} ¦ Repartiment: {0} ¦ В ролях: {0} ¦ التمثيل: {0} ¦ 演员：{0}
Buscando sinopsis… ¦ Looking for a synopsis… ¦ Ricerca della trama… ¦ Recherche du synopsis… ¦ Suche nach Inhaltsangabe… ¦ Buscando sinopse… ¦ Cercant la sinopsi… ¦ Поиск описания… ¦ جارٍ البحث عن الملخص… ¦ 正在查找简介…
Sin descripción disponible ¦ No description available ¦ Nessuna descrizione disponibile ¦ Aucune description disponible ¦ Keine Beschreibung verfügbar ¦ Nenhuma descrição disponível ¦ Cap descripció disponible ¦ Описание недоступно ¦ لا يتوفر وصف ¦ 暂无简介
Sin descripción ¦ No description ¦ Nessuna descrizione ¦ Aucune description ¦ Keine Beschreibung ¦ Sem descrição ¦ Sense descripció ¦ Нет описания ¦ لا يوجد وصف ¦ 无简介
▶ Reproducir ¦ ▶ Play ¦ ▶ Riproduci ¦ ▶ Lire ¦ ▶ Abspielen ¦ ▶ Reproduzir ¦ ▶ Reprodueix ¦ ▶ Смотреть ¦ ▶ تشغيل ¦ ▶ 播放
★ Quitar de Favoritos ¦ ★ Remove from Favorites ¦ ★ Rimuovi dai preferiti ¦ ★ Retirer des favoris ¦ ★ Aus Favoriten entfernen ¦ ★ Remover dos favoritos ¦ ★ Treu de preferits ¦ ★ Убрать из избранного ¦ ★ إزالة من المفضلة ¦ ★ 取消收藏
☆ Añadir a Favoritos ¦ ☆ Add to Favorites ¦ ☆ Aggiungi ai preferiti ¦ ☆ Ajouter aux favoris ¦ ☆ Zu Favoriten ¦ ☆ Adicionar aos favoritos ¦ ☆ Afegeix a preferits ¦ ☆ В избранное ¦ ☆ أضف إلى المفضلة ¦ ☆ 加入收藏
Cargando episodios… ¦ Loading episodes… ¦ Caricamento episodi… ¦ Chargement des épisodes… ¦ Episoden werden geladen… ¦ Carregando episódios… ¦ Carregant episodis… ¦ Загрузка эпизодов… ¦ جارٍ تحميل الحلقات… ¦ 正在加载剧集…
TEMPORADAS ¦ SEASONS ¦ STAGIONI ¦ SAISONS ¦ STAFFELN ¦ TEMPORADAS ¦ TEMPORADES ¦ СЕЗОНЫ ¦ المواسم ¦ 季
Cargando… ¦ Loading… ¦ Caricamento… ¦ Chargement… ¦ Wird geladen… ¦ Carregando… ¦ Carregant… ¦ Загрузка… ¦ جارٍ التحميل… ¦ 加载中…
Sin temporadas disponibles. ¦ No seasons available. ¦ Nessuna stagione disponibile. ¦ Aucune saison disponible. ¦ Keine Staffeln verfügbar. ¦ Nenhuma temporada disponível. ¦ Cap temporada disponible. ¦ Нет доступных сезонов. ¦ لا توجد مواسم متاحة. ¦ 没有可用的季。
Visto — {0} ¦ Watched — {0} ¦ Visto — {0} ¦ Vu — {0} ¦ Gesehen — {0} ¦ Visto — {0} ¦ Vist — {0} ¦ Просмотрено — {0} ¦ شوهد — {0} ¦ 已观看 — {0}
T{0} ¦ S{0} ¦ S{0} ¦ S{0} ¦ S{0} ¦ T{0} ¦ T{0} ¦ С{0} ¦ م{0} ¦ 第{0}季
Automático ¦ Automatic ¦ Automatico ¦ Automatique ¦ Automatisch ¦ Automático ¦ Automàtic ¦ Автоматически ¦ تلقائي ¦ 自动
Pequeño (3 s) ¦ Small (3 s) ¦ Piccolo (3 s) ¦ Petit (3 s) ¦ Klein (3 s) ¦ Pequeno (3 s) ¦ Petit (3 s) ¦ Малый (3 с) ¦ صغير (3 ث) ¦ 小（3 秒）
Normal (5 s) ¦ Normal (5 s) ¦ Normale (5 s) ¦ Normal (5 s) ¦ Normal (5 s) ¦ Normal (5 s) ¦ Normal (5 s) ¦ Обычный (5 с) ¦ عادي (5 ث) ¦ 标准（5 秒）
Grande (10 s) ¦ Large (10 s) ¦ Grande (10 s) ¦ Grand (10 s) ¦ Groß (10 s) ¦ Grande (10 s) ¦ Gran (10 s) ¦ Большой (10 с) ¦ كبير (10 ث) ¦ 大（10 秒）
Muy grande (20 s) ¦ Very large (20 s) ¦ Molto grande (20 s) ¦ Très grand (20 s) ¦ Sehr groß (20 s) ¦ Muito grande (20 s) ¦ Molt gran (20 s) ¦ Очень большой (20 с) ¦ كبير جدًا (20 ث) ¦ 特大（20 秒）
Ultra (30 s) ¦ Ultra (30 s) ¦ Ultra (30 s) ¦ Ultra (30 s) ¦ Ultra (30 s) ¦ Ultra (30 s) ¦ Ultra (30 s) ¦ Ультра (30 с) ¦ فائق (30 ث) ¦ 超大（30 秒）
Sin desfase ¦ No offset ¦ Nessuno sfasamento ¦ Aucun décalage ¦ Keine Verschiebung ¦ Sem desvio ¦ Sense desfasament ¦ Без смещения ¦ بدون إزاحة ¦ 无偏移
Nunca ¦ Never ¦ Mai ¦ Jamais ¦ Nie ¦ Nunca ¦ Mai ¦ Никогда ¦ أبدًا ¦ 从不
Grupos de TV ¦ TV groups ¦ Gruppi TV ¦ Groupes TV ¦ TV-Gruppen ¦ Grupos de TV ¦ Grups de TV ¦ Группы ТВ ¦ مجموعات التلفزيون ¦ 电视分组
Grupos de películas ¦ Movie groups ¦ Gruppi di film ¦ Groupes de films ¦ Filmgruppen ¦ Grupos de filmes ¦ Grups de pel·lícules ¦ Группы фильмов ¦ مجموعات الأفلام ¦ 电影分组
Grupos de series ¦ Series groups ¦ Gruppi di serie ¦ Groupes de séries ¦ Seriengruppen ¦ Grupos de séries ¦ Grups de sèries ¦ Группы сериалов ¦ مجموعات المسلسلات ¦ 剧集分组
Activo: clic en un grupo lo sube · ← → lo mueven ¦ Active: click a group to move it up · ← → move it ¦ Attivo: clic su un gruppo per spostarlo su · ← → lo spostano ¦ Actif : cliquez sur un groupe pour le monter · ← → le déplacent ¦ Aktiv: Klick auf eine Gruppe schiebt sie nach oben · ← → verschieben sie ¦ Ativo: clique num grupo para o subir · ← → movem-no ¦ Actiu: clic en un grup el puja · ← → el mouen ¦ Включено: клик по группе поднимает её · ← → перемещают ¦ مفعّل: انقر على مجموعة لرفعها · ← → لتحريكها ¦ 已启用：点击分组可上移 · ← → 移动分组
Clic en los grupos para subir/bajar ¦ Click groups to move them up/down ¦ Clic sui gruppi per spostarli su/giù ¦ Cliquez sur les groupes pour les monter/descendre ¦ Klicke auf Gruppen, um sie zu verschieben ¦ Clique nos grupos para subir/descer ¦ Clic als grups per pujar/baixar ¦ Нажимайте на группы, чтобы двигать их вверх/вниз ¦ انقر على المجموعات لرفعها أو خفضها ¦ 点击分组可上移/下移
{0} elementos · ▲ subir · ▼ bajar ¦ {0} items · ▲ up · ▼ down ¦ {0} elementi · ▲ su · ▼ giù ¦ {0} éléments · ▲ monter · ▼ descendre ¦ {0} Einträge · ▲ hoch · ▼ runter ¦ {0} itens · ▲ subir · ▼ descer ¦ {0} elements · ▲ puja · ▼ baixa ¦ {0} эл. · ▲ вверх · ▼ вниз ¦ {0} عنصرًا · ▲ أعلى · ▼ أسفل ¦ {0} 项 · ▲ 上移 · ▼ 下移
{0} elementos ¦ {0} items ¦ {0} elementi ¦ {0} éléments ¦ {0} Einträge ¦ {0} itens ¦ {0} elements ¦ {0} эл. ¦ {0} عنصرًا ¦ {0} 项
{0} por lista · {1} visibles · {2} ocultos ¦ {0} by list · {1} visible · {2} hidden ¦ {0} per lista · {1} visibili · {2} nascosti ¦ {0} par liste · {1} visibles · {2} masqués ¦ {0} pro Liste · {1} sichtbar · {2} ausgeblendet ¦ {0} por lista · {1} visíveis · {2} ocultos ¦ {0} per llista · {1} visibles · {2} ocults ¦ {0} по спискам · видимых: {1} · скрытых: {2} ¦ {0} لكل قائمة · {1} ظاهرة · {2} مخفية ¦ {0}（按列表）· {1} 个可见 · {2} 个已隐藏
Cada lista se oculta de forma independiente ¦ Each list is hidden independently ¦ Ogni lista si nasconde in modo indipendente ¦ Chaque liste se masque indépendamment ¦ Jede Liste wird unabhängig ausgeblendet ¦ Cada lista é ocultada de forma independente ¦ Cada llista s'oculta de manera independent ¦ Каждый список скрывается независимо ¦ تُخفى كل قائمة بشكل مستقل ¦ 每个列表独立隐藏
{0} grupos · {1} visibles · {2} ocultos ¦ {0} groups · {1} visible · {2} hidden ¦ {0} gruppi · {1} visibili · {2} nascosti ¦ {0} groupes · {1} visibles · {2} masqués ¦ {0} Gruppen · {1} sichtbar · {2} ausgeblendet ¦ {0} grupos · {1} visíveis · {2} ocultos ¦ {0} grups · {1} visibles · {2} ocults ¦ Групп: {0} · видимых: {1} · скрытых: {2} ¦ {0} مجموعة · {1} ظاهرة · {2} مخفية ¦ {0} 个分组 · {1} 个可见 · {2} 个已隐藏
pulsa para cerrar ¦ press to close ¦ premi per chiudere ¦ appuyez pour fermer ¦ zum Schließen drücken ¦ pressione para fechar ¦ prem per tancar ¦ нажмите, чтобы закрыть ¦ اضغط للإغلاق ¦ 按下以关闭
pulsa para abrir ¦ press to open ¦ premi per aprire ¦ appuyez pour ouvrir ¦ zum Öffnen drücken ¦ pressione para abrir ¦ prem per obrir ¦ нажмите, чтобы открыть ¦ اضغط للفتح ¦ 按下以展开
Mostrar todos · {0} ¦ Show all · {0} ¦ Mostra tutti · {0} ¦ Tout afficher · {0} ¦ Alle anzeigen · {0} ¦ Mostrar todos · {0} ¦ Mostra tots · {0} ¦ Показать все · {0} ¦ إظهار الكل · {0} ¦ 全部显示 · {0}
Ocultar todos · {0} ¦ Hide all · {0} ¦ Nascondi tutti · {0} ¦ Tout masquer · {0} ¦ Alle ausblenden · {0} ¦ Ocultar todos · {0} ¦ Amaga tots · {0} ¦ Скрыть все · {0} ¦ إخفاء الكل · {0} ¦ 全部隐藏 · {0}
Reordenar manual · {0} ¦ Reorder manually · {0} ¦ Riordina manualmente · {0} ¦ Réorganiser manuellement · {0} ¦ Manuell sortieren · {0} ¦ Reordenar manualmente · {0} ¦ Reordena manualment · {0} ¦ Ручная сортировка · {0} ¦ إعادة ترتيب يدوية · {0} ¦ 手动排序 · {0}
Reordenar manual ¦ Reorder manually ¦ Riordina manualmente ¦ Réorganiser manuellement ¦ Manuell sortieren ¦ Reordenar manualmente ¦ Reordena manualment ¦ Ручная сортировка ¦ إعادة ترتيب يدوية ¦ 手动排序
{0}: {1} visibles · {2} ocultos ¦ {0}: {1} visible · {2} hidden ¦ {0}: {1} visibili · {2} nascosti ¦ {0} : {1} visibles · {2} masqués ¦ {0}: {1} sichtbar · {2} ausgeblendet ¦ {0}: {1} visíveis · {2} ocultos ¦ {0}: {1} visibles · {2} ocults ¦ {0}: видимых {1} · скрытых {2} ¦ {0}: {1} ظاهرة · {2} مخفية ¦ {0}：{1} 个可见 · {2} 个已隐藏
{0} visibles · {1} ocultos ¦ {0} visible · {1} hidden ¦ {0} visibili · {1} nascosti ¦ {0} visibles · {1} masqués ¦ {0} sichtbar · {1} ausgeblendet ¦ {0} visíveis · {1} ocultos ¦ {0} visibles · {1} ocults ¦ Видимых: {0} · скрытых: {1} ¦ {0} ظاهرة · {1} مخفية ¦ {0} 个可见 · {1} 个已隐藏
Mostrar todos los grupos ¦ Show all groups ¦ Mostra tutti i gruppi ¦ Afficher tous les groupes ¦ Alle Gruppen anzeigen ¦ Mostrar todos os grupos ¦ Mostra tots els grups ¦ Показать все группы ¦ إظهار كل المجموعات ¦ 显示所有分组
Ocultar todos los grupos ¦ Hide all groups ¦ Nascondi tutti i gruppi ¦ Masquer tous les groupes ¦ Alle Gruppen ausblenden ¦ Ocultar todos os grupos ¦ Amaga tots els grups ¦ Скрыть все группы ¦ إخفاء كل المجموعات ¦ 隐藏所有分组
Requiere confirmación si hay muchos ¦ Needs confirmation if there are many ¦ Richiede conferma se sono molti ¦ Confirmation requise s'il y en a beaucoup ¦ Bei vielen ist eine Bestätigung nötig ¦ Requer confirmação se houver muitos ¦ Requereix confirmació si n'hi ha molts ¦ Требуется подтверждение, если групп много ¦ يتطلب تأكيدًا إذا كان العدد كبيرًا ¦ 数量较多时需要确认
Pulsa otra vez «Ocultar todos» para confirmar ({0} grupos) ¦ Press “Hide all” again to confirm ({0} groups) ¦ Premi di nuovo «Nascondi tutti» per confermare ({0} gruppi) ¦ Appuyez de nouveau sur « Tout masquer » pour confirmer ({0} groupes) ¦ Drücke erneut auf „Alle ausblenden“, um zu bestätigen ({0} Gruppen) ¦ Pressione novamente «Ocultar todos» para confirmar ({0} grupos) ¦ Prem de nou «Amaga tots» per confirmar ({0} grups) ¦ Нажмите «Скрыть все» ещё раз для подтверждения (групп: {0}) ¦ اضغط «إخفاء الكل» مرة أخرى للتأكيد ({0} مجموعة) ¦ 再次点击“全部隐藏”以确认（{0} 个分组）
Gestionar grupos de TV ¦ Manage TV groups ¦ Gestisci gruppi TV ¦ Gérer les groupes TV ¦ TV-Gruppen verwalten ¦ Gerir grupos de TV ¦ Gestiona els grups de TV ¦ Управление группами ТВ ¦ إدارة مجموعات التلفزيون ¦ 管理电视分组
Gestionar grupos de películas ¦ Manage movie groups ¦ Gestisci gruppi di film ¦ Gérer les groupes de films ¦ Filmgruppen verwalten ¦ Gerir grupos de filmes ¦ Gestiona els grups de pel·lícules ¦ Управление группами фильмов ¦ إدارة مجموعات الأفلام ¦ 管理电影分组
Gestionar grupos de series ¦ Manage series groups ¦ Gestisci gruppi di serie ¦ Gérer les groupes de séries ¦ Seriengruppen verwalten ¦ Gerir grupos de séries ¦ Gestiona els grups de sèries ¦ Управление группами сериалов ¦ إدارة مجموعات المسلسلات ¦ 管理剧集分组
Gestionar grupos · TV ¦ Manage groups · TV ¦ Gestisci gruppi · TV ¦ Gérer les groupes · TV ¦ Gruppen verwalten · TV ¦ Gerir grupos · TV ¦ Gestiona els grups · TV ¦ Управление группами · ТВ ¦ إدارة المجموعات · التلفزيون ¦ 管理分组 · 电视
Gestionar grupos · Películas ¦ Manage groups · Movies ¦ Gestisci gruppi · Film ¦ Gérer les groupes · Films ¦ Gruppen verwalten · Filme ¦ Gerir grupos · Filmes ¦ Gestiona els grups · Pel·lícules ¦ Управление группами · Фильмы ¦ إدارة المجموعات · الأفلام ¦ 管理分组 · 电影
Gestionar grupos · Series ¦ Manage groups · Series ¦ Gestisci gruppi · Serie ¦ Gérer les groupes · Séries ¦ Gruppen verwalten · Serien ¦ Gerir grupos · Séries ¦ Gestiona els grups · Sèries ¦ Управление группами · Сериалы ¦ إدارة المجموعات · المسلسلات ¦ 管理分组 · 剧集
Abrir el último canal al iniciar ¦ Open the last channel on start ¦ Apri l'ultimo canale all'avvio ¦ Ouvrir la dernière chaîne au démarrage ¦ Beim Start den letzten Sender öffnen ¦ Abrir o último canal ao iniciar ¦ Obre l'últim canal en iniciar ¦ Открывать последний канал при запуске ¦ فتح آخر قناة عند التشغيل ¦ 启动时打开上次的频道
Pasar al siguiente canal si falla ¦ Switch to the next channel on failure ¦ Passa al canale successivo in caso di errore ¦ Passer à la chaîne suivante en cas d'échec ¦ Bei Fehler zum nächsten Sender wechseln ¦ Passar ao canal seguinte se falhar ¦ Passa al canal següent si falla ¦ Переключаться на следующий канал при ошибке ¦ الانتقال إلى القناة التالية عند الفشل ¦ 失败时切换到下一个频道
Ahorro de pantalla OLED ¦ OLED screen saver ¦ Salvaschermo OLED ¦ Économiseur d'écran OLED ¦ OLED-Bildschirmschoner ¦ Protetor de ecrã OLED ¦ Estalvi de pantalla OLED ¦ Экранная заставка OLED ¦ حافظ شاشة OLED ¦ OLED 屏保
Desactivado ¦ Off ¦ Disattivato ¦ Désactivé ¦ Aus ¦ Desativado ¦ Desactivat ¦ Выключено ¦ معطّل ¦ 已关闭
5 min ¦ 5 min ¦ 5 min ¦ 5 min ¦ 5 Min. ¦ 5 min ¦ 5 min ¦ 5 мин ¦ 5 د ¦ 5 分钟
10 min ¦ 10 min ¦ 10 min ¦ 10 min ¦ 10 Min. ¦ 10 min ¦ 10 min ¦ 10 мин ¦ 10 د ¦ 10 分钟
20 min ¦ 20 min ¦ 20 min ¦ 20 min ¦ 20 Min. ¦ 20 min ¦ 20 min ¦ 20 мин ¦ 20 د ¦ 20 分钟
Copia de seguridad (USB) ¦ Backup (USB) ¦ Backup (USB) ¦ Sauvegarde (USB) ¦ Sicherung (USB) ¦ Cópia de segurança (USB) ¦ Còpia de seguretat (USB) ¦ Резервная копия (USB) ¦ نسخ احتياطي (USB) ¦ 备份（USB）
Restaurar copia (USB) ¦ Restore backup (USB) ¦ Ripristina backup (USB) ¦ Restaurer la sauvegarde (USB) ¦ Sicherung wiederherstellen (USB) ¦ Restaurar cópia (USB) ¦ Restaura la còpia (USB) ¦ Восстановить копию (USB) ¦ استعادة النسخة (USB) ¦ 恢复备份（USB）
Borrar caché de imágenes ¦ Clear image cache ¦ Svuota cache immagini ¦ Vider le cache d'images ¦ Bildcache leeren ¦ Limpar cache de imagens ¦ Esborra la memòria cau d'imatges ¦ Очистить кэш изображений ¦ مسح ذاكرة الصور المؤقتة ¦ 清除图片缓存
Caché de imágenes borrada ¦ Image cache cleared ¦ Cache immagini svuotata ¦ Cache d'images vidé ¦ Bildcache geleert ¦ Cache de imagens limpa ¦ Memòria cau d'imatges esborrada ¦ Кэш изображений очищен ¦ تم مسح ذاكرة الصور المؤقتة ¦ 图片缓存已清除
Descargando APK y ZIP… ¦ Downloading APK and ZIP… ¦ Download di APK e ZIP… ¦ Téléchargement de l'APK et du ZIP… ¦ APK und ZIP werden heruntergeladen… ¦ A transferir APK e ZIP… ¦ Baixant APK i ZIP… ¦ Загрузка APK и ZIP… ¦ جارٍ تنزيل APK وZIP… ¦ 正在下载 APK 和 ZIP…
Descargar actualización / Exportar APK y ZIP ¦ Download update / Export APK and ZIP ¦ Scarica aggiornamento / Esporta APK e ZIP ¦ Télécharger la mise à jour / Exporter APK et ZIP ¦ Update herunterladen / APK und ZIP exportieren ¦ Transferir atualização / Exportar APK e ZIP ¦ Baixa l'actualització / Exporta APK i ZIP ¦ Скачать обновление / Экспорт APK и ZIP ¦ تنزيل التحديث / تصدير APK وZIP ¦ 下载更新 / 导出 APK 和 ZIP
Guardar en Download/NebulaTV ¦ Save to Download/NebulaTV ¦ Salva in Download/NebulaTV ¦ Enregistrer dans Download/NebulaTV ¦ In Download/NebulaTV speichern ¦ Guardar em Download/NebulaTV ¦ Desa a Download/NebulaTV ¦ Сохранить в Download/NebulaTV ¦ الحفظ في Download/NebulaTV ¦ 保存到 Download/NebulaTV
No se pudo descargar la actualización: {0} ¦ Could not download the update: {0} ¦ Impossibile scaricare l'aggiornamento: {0} ¦ Impossible de télécharger la mise à jour : {0} ¦ Update konnte nicht heruntergeladen werden: {0} ¦ Não foi possível transferir a atualização: {0} ¦ No s'ha pogut baixar l'actualització: {0} ¦ Не удалось скачать обновление: {0} ¦ تعذّر تنزيل التحديث: {0} ¦ 无法下载更新：{0}
No disponible ¦ Not available ¦ Non disponibile ¦ Non disponible ¦ Nicht verfügbar ¦ Indisponível ¦ No disponible ¦ Недоступно ¦ غير متاح ¦ 不可用
Lista ¦ List ¦ Lista ¦ Liste ¦ Liste ¦ Lista ¦ Llista ¦ Список ¦ قائمة ¦ 列表
{0} canales · {1} películas · {2} series · Caduca: {3} ¦ {0} channels · {1} movies · {2} series · Expires: {3} ¦ {0} canali · {1} film · {2} serie · Scade: {3} ¦ {0} chaînes · {1} films · {2} séries · Expire : {3} ¦ {0} Sender · {1} Filme · {2} Serien · Läuft ab: {3} ¦ {0} canais · {1} filmes · {2} séries · Expira: {3} ¦ {0} canals · {1} pel·lícules · {2} sèries · Caduca: {3} ¦ Каналов: {0} · фильмов: {1} · сериалов: {2} · Истекает: {3} ¦ {0} قناة · {1} فيلمًا · {2} مسلسلًا · ينتهي: {3} ¦ {0} 个频道 · {1} 部电影 · {2} 部剧集 · 到期：{3}
Añadir lista Xtream Codes ¦ Add Xtream Codes list ¦ Aggiungi lista Xtream Codes ¦ Ajouter une liste Xtream Codes ¦ Xtream-Codes-Liste hinzufügen ¦ Adicionar lista Xtream Codes ¦ Afegeix una llista Xtream Codes ¦ Добавить список Xtream Codes ¦ إضافة قائمة Xtream Codes ¦ 添加 Xtream Codes 列表
Añadir lista M3U (URL) ¦ Add M3U list (URL) ¦ Aggiungi lista M3U (URL) ¦ Ajouter une liste M3U (URL) ¦ M3U-Liste hinzufügen (URL) ¦ Adicionar lista M3U (URL) ¦ Afegeix una llista M3U (URL) ¦ Добавить список M3U (URL) ¦ إضافة قائمة M3U (رابط) ¦ 添加 M3U 列表（URL）
Añadir lista M3U (archivo USB) ¦ Add M3U list (USB file) ¦ Aggiungi lista M3U (file USB) ¦ Ajouter une liste M3U (fichier USB) ¦ M3U-Liste hinzufügen (USB-Datei) ¦ Adicionar lista M3U (ficheiro USB) ¦ Afegeix una llista M3U (fitxer USB) ¦ Добавить список M3U (файл USB) ¦ إضافة قائمة M3U (ملف USB) ¦ 添加 M3U 列表（USB 文件）
Añadir portal MAC / MAG ¦ Add MAC / MAG portal ¦ Aggiungi portale MAC / MAG ¦ Ajouter un portail MAC / MAG ¦ MAC-/MAG-Portal hinzufügen ¦ Adicionar portal MAC / MAG ¦ Afegeix un portal MAC / MAG ¦ Добавить портал MAC / MAG ¦ إضافة بوابة MAC / MAG ¦ 添加 MAC / MAG 门户
Editar o eliminar listas ¦ Edit or delete lists ¦ Modifica o elimina liste ¦ Modifier ou supprimer des listes ¦ Listen bearbeiten oder löschen ¦ Editar ou eliminar listas ¦ Edita o elimina llistes ¦ Изменить или удалить списки ¦ تعديل القوائم أو حذفها ¦ 编辑或删除列表
Última actualización ¦ Last update ¦ Ultimo aggiornamento ¦ Dernière mise à jour ¦ Letzte Aktualisierung ¦ Última atualização ¦ Última actualització ¦ Последнее обновление ¦ آخر تحديث ¦ 上次更新
Actualizando… ¦ Updating… ¦ Aggiornamento… ¦ Mise à jour… ¦ Wird aktualisiert… ¦ A atualizar… ¦ Actualitzant… ¦ Обновление… ¦ جارٍ التحديث… ¦ 正在更新…
Actualizar lista ¦ Update list ¦ Aggiorna lista ¦ Actualiser la liste ¦ Liste aktualisieren ¦ Atualizar lista ¦ Actualitza la llista ¦ Обновить список ¦ تحديث القائمة ¦ 更新列表
Elegir lista y secciones ¦ Choose list and sections ¦ Scegli lista e sezioni ¦ Choisir la liste et les sections ¦ Liste und Bereiche wählen ¦ Escolher lista e secções ¦ Tria llista i seccions ¦ Выбрать список и разделы ¦ اختيار القائمة والأقسام ¦ 选择列表和分区
No hay lista guardada ¦ No saved list ¦ Nessuna lista salvata ¦ Aucune liste enregistrée ¦ Keine gespeicherte Liste ¦ Nenhuma lista guardada ¦ Cap llista desada ¦ Нет сохранённого списка ¦ لا توجد قائمة محفوظة ¦ 没有已保存的列表
Borrar lista guardada ¦ Delete saved list ¦ Elimina lista salvata ¦ Supprimer la liste enregistrée ¦ Gespeicherte Liste löschen ¦ Apagar lista guardada ¦ Esborra la llista desada ¦ Удалить сохранённый список ¦ حذف القائمة المحفوظة ¦ 删除已保存的列表
Mantiene usuario, contraseña y ajustes ¦ Keeps username, password and settings ¦ Mantiene utente, password e impostazioni ¦ Conserve l'identifiant, le mot de passe et les réglages ¦ Behält Benutzername, Passwort und Einstellungen ¦ Mantém utilizador, palavra-passe e definições ¦ Manté usuari, contrasenya i configuració ¦ Сохраняет логин, пароль и настройки ¦ يحتفظ باسم المستخدم وكلمة المرور والإعدادات ¦ 保留用户名、密码和设置
URL de EPG externa ¦ External EPG URL ¦ URL EPG esterno ¦ URL EPG externe ¦ Externe EPG-URL ¦ URL de EPG externo ¦ URL d'EPG extern ¦ Внешний URL EPG ¦ رابط EPG خارجي ¦ 外部 EPG 网址
Usar la de la lista ¦ Use the list's own ¦ Usa quello della lista ¦ Utiliser celui de la liste ¦ Die der Liste verwenden ¦ Usar o da lista ¦ Utilitza el de la llista ¦ Использовать из списка ¦ استخدام رابط القائمة ¦ 使用列表自带的
URL de EPG (XMLTV) ¦ EPG URL (XMLTV) ¦ URL EPG (XMLTV) ¦ URL EPG (XMLTV) ¦ EPG-URL (XMLTV) ¦ URL de EPG (XMLTV) ¦ URL d'EPG (XMLTV) ¦ URL EPG (XMLTV) ¦ رابط EPG (XMLTV) ¦ EPG 网址（XMLTV）
Actualizar EPG ahora ¦ Update EPG now ¦ Aggiorna EPG ora ¦ Actualiser l'EPG maintenant ¦ EPG jetzt aktualisieren ¦ Atualizar EPG agora ¦ Actualitza l'EPG ara ¦ Обновить EPG сейчас ¦ تحديث EPG الآن ¦ 立即更新 EPG
Actualización automática ¦ Automatic update ¦ Aggiornamento automatico ¦ Mise à jour automatique ¦ Automatische Aktualisierung ¦ Atualização automática ¦ Actualització automàtica ¦ Автообновление ¦ التحديث التلقائي ¦ 自动更新
Cada hora ¦ Every hour ¦ Ogni ora ¦ Toutes les heures ¦ Stündlich ¦ A cada hora ¦ Cada hora ¦ Каждый час ¦ كل ساعة ¦ 每小时
Cada 3 horas ¦ Every 3 hours ¦ Ogni 3 ore ¦ Toutes les 3 heures ¦ Alle 3 Stunden ¦ A cada 3 horas ¦ Cada 3 hores ¦ Каждые 3 часа ¦ كل 3 ساعات ¦ 每 3 小时
Cada 6 horas ¦ Every 6 hours ¦ Ogni 6 ore ¦ Toutes les 6 heures ¦ Alle 6 Stunden ¦ A cada 6 horas ¦ Cada 6 hores ¦ Каждые 6 часов ¦ كل 6 ساعات ¦ 每 6 小时
Cada 12 horas ¦ Every 12 hours ¦ Ogni 12 ore ¦ Toutes les 12 heures ¦ Alle 12 Stunden ¦ A cada 12 horas ¦ Cada 12 hores ¦ Каждые 12 часов ¦ كل 12 ساعة ¦ 每 12 小时
Cada día ¦ Every day ¦ Ogni giorno ¦ Tous les jours ¦ Täglich ¦ Todos os dias ¦ Cada dia ¦ Каждый день ¦ كل يوم ¦ 每天
Horas visibles en la guía ¦ Visible hours in the guide ¦ Ore visibili nella guida ¦ Heures visibles dans le guide ¦ Sichtbare Stunden im Programm ¦ Horas visíveis no guia ¦ Hores visibles a la guia ¦ Видимые часы в программе ¦ الساعات الظاهرة في الدليل ¦ 节目指南可见小时数
2 horas ¦ 2 hours ¦ 2 ore ¦ 2 heures ¦ 2 Stunden ¦ 2 horas ¦ 2 hores ¦ 2 часа ¦ ساعتان ¦ 2 小时
3 horas ¦ 3 hours ¦ 3 ore ¦ 3 heures ¦ 3 Stunden ¦ 3 horas ¦ 3 hores ¦ 3 часа ¦ 3 ساعات ¦ 3 小时
4 horas ¦ 4 hours ¦ 4 ore ¦ 4 heures ¦ 4 Stunden ¦ 4 horas ¦ 4 hores ¦ 4 часа ¦ 4 ساعات ¦ 4 小时
Desfase horario de la guía ¦ Guide time offset ¦ Sfasamento orario della guida ¦ Décalage horaire du guide ¦ Zeitverschiebung des Programms ¦ Desfasamento horário do guia ¦ Desfasament horari de la guia ¦ Сдвиг времени программы ¦ إزاحة وقت الدليل ¦ 节目指南时差
Borrar caché de EPG ¦ Clear EPG cache ¦ Svuota cache EPG ¦ Vider le cache EPG ¦ EPG-Cache leeren ¦ Limpar cache de EPG ¦ Esborra la memòria cau d'EPG ¦ Очистить кэш EPG ¦ مسح ذاكرة EPG المؤقتة ¦ 清除 EPG 缓存
Caché de EPG borrada ¦ EPG cache cleared ¦ Cache EPG svuotata ¦ Cache EPG vidé ¦ EPG-Cache geleert ¦ Cache de EPG limpa ¦ Memòria cau d'EPG esborrada ¦ Кэш EPG очищен ¦ تم مسح ذاكرة EPG المؤقتة ¦ EPG 缓存已清除
Tamaño del texto de la guía ¦ Guide text size ¦ Dimensione del testo della guida ¦ Taille du texte du guide ¦ Textgröße im Programm ¦ Tamanho do texto do guia ¦ Mida del text de la guia ¦ Размер текста программы ¦ حجم نص الدليل ¦ 节目指南文字大小
Pequeño ¦ Small ¦ Piccolo ¦ Petit ¦ Klein ¦ Pequeno ¦ Petit ¦ Маленький ¦ صغير ¦ 小
Mediano ¦ Medium ¦ Medio ¦ Moyen ¦ Mittel ¦ Médio ¦ Mitjà ¦ Средний ¦ متوسط ¦ 中
Grande ¦ Large ¦ Grande ¦ Grand ¦ Groß ¦ Grande ¦ Gran ¦ Большой ¦ كبير ¦ 大
Mostrar número de canal ¦ Show channel number ¦ Mostra numero del canale ¦ Afficher le numéro de chaîne ¦ Sendernummer anzeigen ¦ Mostrar número do canal ¦ Mostra el número de canal ¦ Показывать номер канала ¦ إظهار رقم القناة ¦ 显示频道号
Relación de aspecto ¦ Aspect ratio ¦ Rapporto d'aspetto ¦ Format d'image ¦ Seitenverhältnis ¦ Relação de aspeto ¦ Relació d'aspecte ¦ Соотношение сторон ¦ نسبة العرض إلى الارتفاع ¦ 画面比例
Automática ¦ Automatic ¦ Automatica ¦ Automatique ¦ Automatisch ¦ Automática ¦ Automàtica ¦ Авто ¦ تلقائية ¦ 自动
Zoom ¦ Zoom ¦ Zoom ¦ Zoom ¦ Zoom ¦ Zoom ¦ Zoom ¦ Масштаб ¦ تكبير ¦ 缩放
Estirar ¦ Stretch ¦ Allunga ¦ Étirer ¦ Strecken ¦ Esticar ¦ Estira ¦ Растянуть ¦ تمديد ¦ 拉伸
Tamaño de subtítulos ¦ Subtitle size ¦ Dimensione dei sottotitoli ¦ Taille des sous-titres ¦ Untertitelgröße ¦ Tamanho das legendas ¦ Mida dels subtítols ¦ Размер субтитров ¦ حجم الترجمة ¦ 字幕大小
Normal ¦ Normal ¦ Normale ¦ Normal ¦ Normal ¦ Normal ¦ Normal ¦ Обычный ¦ عادي ¦ 标准
Muy grande ¦ Very large ¦ Molto grande ¦ Très grand ¦ Sehr groß ¦ Muito grande ¦ Molt gran ¦ Очень большой ¦ كبير جدًا ¦ 特大
Tamaño del buffer ¦ Buffer size ¦ Dimensione del buffer ¦ Taille du tampon ¦ Puffergröße ¦ Tamanho do buffer ¦ Mida de la memòria intermèdia ¦ Размер буфера ¦ حجم المخزن المؤقت ¦ 缓冲区大小
Descodificador de vídeo ¦ Video decoder ¦ Decodificatore video ¦ Décodeur vidéo ¦ Video-Decoder ¦ Descodificador de vídeo ¦ Descodificador de vídeo ¦ Видеодекодер ¦ مفكك ترميز الفيديو ¦ 视频解码器
Hardware ¦ Hardware ¦ Hardware ¦ Hardware ¦ Hardware ¦ Hardware ¦ Hardware ¦ Аппаратный ¦ العتاد ¦ 硬件
Hardware+ ¦ Hardware+ ¦ Hardware+ ¦ Hardware+ ¦ Hardware+ ¦ Hardware+ ¦ Hardware+ ¦ Аппаратный+ ¦ العتاد+ ¦ 硬件+
Software ¦ Software ¦ Software ¦ Logiciel ¦ Software ¦ Software ¦ Programari ¦ Программный ¦ البرمجيات ¦ 软件
Aceleración por hardware ¦ Hardware acceleration ¦ Accelerazione hardware ¦ Accélération matérielle ¦ Hardwarebeschleunigung ¦ Aceleração por hardware ¦ Acceleració per maquinari ¦ Аппаратное ускорение ¦ تسريع الأجهزة ¦ 硬件加速
Auto frame rate (AFR) ¦ Auto frame rate (AFR) ¦ Frame rate automatico (AFR) ¦ Fréquence d'images auto (AFR) ¦ Automatische Bildrate (AFR) ¦ Taxa de fotogramas automática (AFR) ¦ Freqüència de fotogrames automàtica (AFR) ¦ Авто частота кадров (AFR) ¦ معدل الإطارات التلقائي (AFR) ¦ 自动帧率 (AFR)
Audio passthrough ¦ Audio passthrough ¦ Audio passthrough ¦ Audio passthrough ¦ Audio-Passthrough ¦ Audio passthrough ¦ Audio passthrough ¦ Passthrough аудио ¦ تمرير الصوت (Passthrough) ¦ 音频直通
Calidad por defecto ¦ Default quality ¦ Qualità predefinita ¦ Qualité par défaut ¦ Standardqualität ¦ Qualidade predefinida ¦ Qualitat per defecte ¦ Качество по умолчанию ¦ الجودة الافتراضية ¦ 默认画质
Limitar a 1080p (menos calor) ¦ Limit to 1080p (less heat) ¦ Limita a 1080p (meno calore) ¦ Limiter à 1080p (moins de chaleur) ¦ Auf 1080p begrenzen (weniger Wärme) ¦ Limitar a 1080p (menos calor) ¦ Limita a 1080p (menys calor) ¦ Ограничить 1080p (меньше нагрев) ¦ تحديد 1080p (حرارة أقل) ¦ 限制为 1080p（更少发热）
Anti-freeze (reconectar si se congela) ¦ Anti-freeze (reconnect if it freezes) ¦ Anti-freeze (riconnetti se si blocca) ¦ Anti-gel (reconnecter en cas de blocage) ¦ Anti-Freeze (bei Einfrieren neu verbinden) ¦ Anti-freeze (religar se congelar) ¦ Anti-freeze (reconnecta si es congela) ¦ Анти-зависание (переподключение при зависании) ¦ منع التجمّد (إعادة الاتصال عند التجمّد) ¦ 防卡死（卡住时重新连接）
Idioma de audio ¦ Audio language ¦ Lingua audio ¦ Langue audio ¦ Audiosprache ¦ Idioma do áudio ¦ Idioma de l'àudio ¦ Язык аудио ¦ لغة الصوت ¦ 音频语言
Subtítulos activados por defecto ¦ Subtitles on by default ¦ Sottotitoli attivi per impostazione predefinita ¦ Sous-titres activés par défaut ¦ Untertitel standardmäßig aktiv ¦ Legendas ativadas por predefinição ¦ Subtítols activats per defecte ¦ Субтитры включены по умолчанию ¦ الترجمة مفعّلة افتراضيًا ¦ 默认开启字幕
Idioma de subtítulos ¦ Subtitle language ¦ Lingua dei sottotitoli ¦ Langue des sous-titres ¦ Untertitelsprache ¦ Idioma das legendas ¦ Idioma dels subtítols ¦ Язык субтитров ¦ لغة الترجمة ¦ 字幕语言
Sincronización audio/vídeo ¦ Audio/video sync ¦ Sincronizzazione audio/video ¦ Synchronisation audio/vidéo ¦ Audio-/Video-Synchronisierung ¦ Sincronização áudio/vídeo ¦ Sincronització àudio/vídeo ¦ Синхронизация аудио/видео ¦ مزامنة الصوت/الفيديو ¦ 音视频同步
Desfase de subtítulos ¦ Subtitle offset ¦ Sfasamento dei sottotitoli ¦ Décalage des sous-titres ¦ Untertitelversatz ¦ Desfasamento das legendas ¦ Desfasament dels subtítols ¦ Сдвиг субтитров ¦ إزاحة الترجمة ¦ 字幕偏移
Estilo de subtítulos ¦ Subtitle style ¦ Stile dei sottotitoli ¦ Style des sous-titres ¦ Untertitelstil ¦ Estilo das legendas ¦ Estil dels subtítols ¦ Стиль субтитров ¦ نمط الترجمة ¦ 字幕样式
Blanco ¦ White ¦ Bianco ¦ Blanc ¦ Weiß ¦ Branco ¦ Blanc ¦ Белый ¦ أبيض ¦ 白色
Amarillo ¦ Yellow ¦ Giallo ¦ Jaune ¦ Gelb ¦ Amarelo ¦ Groc ¦ Жёлтый ¦ أصفر ¦ 黄色
Contorno ¦ Outline ¦ Contorno ¦ Contour ¦ Kontur ¦ Contorno ¦ Contorn ¦ Контур ¦ حدود ¦ 描边
Sombra ¦ Shadow ¦ Ombra ¦ Ombre ¦ Schatten ¦ Sombra ¦ Ombra ¦ Тень ¦ ظل ¦ 阴影
Fondo negro ¦ Black background ¦ Sfondo nero ¦ Fond noir ¦ Schwarzer Hintergrund ¦ Fundo preto ¦ Fons negre ¦ Чёрный фон ¦ خلفية سوداء ¦ 黑色背景
Posición de subtítulos ¦ Subtitle position ¦ Posizione dei sottotitoli ¦ Position des sous-titres ¦ Untertitelposition ¦ Posição das legendas ¦ Posició dels subtítols ¦ Положение субтитров ¦ موضع الترجمة ¦ 字幕位置
{0}% desde abajo ¦ {0}% from the bottom ¦ {0}% dal basso ¦ {0}% depuis le bas ¦ {0}% von unten ¦ {0}% a partir de baixo ¦ {0}% des de baix ¦ {0}% от низа ¦ {0}% من الأسفل ¦ 距底部 {0}%
Reproductor ¦ Player ¦ Lettore ¦ Lecteur ¦ Player ¦ Reprodutor ¦ Reproductor ¦ Плеер ¦ المشغّل ¦ 播放器
Interno ¦ Internal ¦ Interno ¦ Interne ¦ Intern ¦ Interno ¦ Intern ¦ Встроенный ¦ داخلي ¦ 内置
Externo ¦ External ¦ Esterno ¦ Externe ¦ Extern ¦ Externo ¦ Extern ¦ Внешний ¦ خارجي ¦ 外部
Aplicación externa ¦ External app ¦ App esterna ¦ Application externe ¦ Externe App ¦ Aplicação externa ¦ Aplicació externa ¦ Внешнее приложение ¦ تطبيق خارجي ¦ 外部应用
Medir red y limitar calidad ¦ Measure network and limit quality ¦ Misura la rete e limita la qualità ¦ Mesurer le réseau et limiter la qualité ¦ Netzwerk messen und Qualität begrenzen ¦ Medir a rede e limitar a qualidade ¦ Mesura la xarxa i limita la qualitat ¦ Измерить сеть и ограничить качество ¦ قياس الشبكة وتحديد الجودة ¦ 测速并限制画质
Velocidad de la rueda del ratón ¦ Mouse wheel speed ¦ Velocità della rotellina del mouse ¦ Vitesse de la molette de la souris ¦ Mausrad-Geschwindigkeit ¦ Velocidade da roda do rato ¦ Velocitat de la roda del ratolí ¦ Скорость колёсика мыши ¦ سرعة عجلة الفأرة ¦ 鼠标滚轮速度
Lenta ¦ Slow ¦ Lenta ¦ Lente ¦ Langsam ¦ Lenta ¦ Lenta ¦ Медленно ¦ بطيئة ¦ 慢
Rápida ¦ Fast ¦ Veloce ¦ Rapide ¦ Schnell ¦ Rápida ¦ Ràpida ¦ Быстро ¦ سريعة ¦ 快
Clic derecho = Atrás ¦ Right click = Back ¦ Clic destro = Indietro ¦ Clic droit = Retour ¦ Rechtsklick = Zurück ¦ Clique direito = Voltar ¦ Clic dret = Enrere ¦ Правый клик = Назад ¦ النقر الأيمن = رجوع ¦ 右键 = 返回
Atajos ¦ Shortcuts ¦ Scorciatoie ¦ Raccourcis ¦ Tastenkürzel ¦ Atalhos ¦ Dreceres ¦ Горячие клавиши ¦ اختصارات ¦ 快捷键
↑↓ canal · ←→ guía · OK pantalla completa ¦ ↑↓ channel · ←→ guide · OK full screen ¦ ↑↓ canale · ←→ guida · OK schermo intero ¦ ↑↓ chaîne · ←→ guide · OK plein écran ¦ ↑↓ Sender · ←→ Programm · OK Vollbild ¦ ↑↓ canal · ←→ guia · OK ecrã inteiro ¦ ↑↓ canal · ←→ guia · OK pantalla completa ¦ ↑↓ канал · ←→ программа · OK полный экран ¦ ↑↓ القناة · ←→ الدليل · OK ملء الشاشة ¦ ↑↓ 频道 · ←→ 指南 · OK 全屏
Menú / ★ ¦ Menu / ★ ¦ Menu / ★ ¦ Menu / ★ ¦ Menü / ★ ¦ Menu / ★ ¦ Menú / ★ ¦ Меню / ★ ¦ القائمة / ★ ¦ 菜单 / ★
Añadir o quitar de favoritos ¦ Add or remove from favorites ¦ Aggiungi o rimuovi dai preferiti ¦ Ajouter ou retirer des favoris ¦ Zu Favoriten hinzufügen oder entfernen ¦ Adicionar ou remover dos favoritos ¦ Afegeix o treu de preferits ¦ Добавить в избранное или убрать ¦ إضافة أو إزالة من المفضلة ¦ 添加或移除收藏
Atrás ¦ Back ¦ Indietro ¦ Retour ¦ Zurück ¦ Voltar ¦ Enrere ¦ Назад ¦ رجوع ¦ 返回
Volver / cerrar ¦ Go back / close ¦ Torna indietro / chiudi ¦ Revenir / fermer ¦ Zurück / schließen ¦ Voltar / fechar ¦ Torna / tanca ¦ Назад / закрыть ¦ رجوع / إغلاق ¦ 返回 / 关闭
Perfiles (infantil, PIN, categorías bloqueadas) ¦ Profiles (kids, PIN, blocked categories) ¦ Profili (bambini, PIN, categorie bloccate) ¦ Profils (enfants, PIN, catégories bloquées) ¦ Profile (Kinder, PIN, gesperrte Kategorien) ¦ Perfis (infantil, PIN, categorias bloqueadas) ¦ Perfils (infantil, PIN, categories bloquejades) ¦ Профили (детский, PIN, заблокированные категории) ¦ الملفات (للأطفال، PIN، فئات محظورة) ¦ 个人资料（儿童、PIN、已屏蔽分类）
PIN global (opcional) ¦ Global PIN (optional) ¦ PIN globale (facoltativo) ¦ PIN global (facultatif) ¦ Globale PIN (optional) ¦ PIN global (opcional) ¦ PIN global (opcional) ¦ Общий PIN (необязательно) ¦ رمز PIN عام (اختياري) ¦ 全局 PIN（可选）
Desactivado · configure un PIN de 4 dígitos ¦ Off · set a 4-digit PIN ¦ Disattivato · imposta un PIN di 4 cifre ¦ Désactivé · définissez un PIN à 4 chiffres ¦ Aus · 4-stellige PIN festlegen ¦ Desativado · defina um PIN de 4 dígitos ¦ Desactivat · configura un PIN de 4 dígits ¦ Выключено · задайте PIN из 4 цифр ¦ معطّل · عيّن رمز PIN من 4 أرقام ¦ 已关闭 · 请设置 4 位 PIN
Activado · 4 dígitos ¦ On · 4 digits ¦ Attivato · 4 cifre ¦ Activé · 4 chiffres ¦ Ein · 4 Ziffern ¦ Ativado · 4 dígitos ¦ Activat · 4 dígits ¦ Включено · 4 цифры ¦ مفعّل · 4 أرقام ¦ 已开启 · 4 位
Nuevo PIN global (4 dígitos) ¦ New global PIN (4 digits) ¦ Nuovo PIN globale (4 cifre) ¦ Nouveau PIN global (4 chiffres) ¦ Neue globale PIN (4 Ziffern) ¦ Novo PIN global (4 dígitos) ¦ Nou PIN global (4 dígits) ¦ Новый общий PIN (4 цифры) ¦ رمز PIN عام جديد (4 أرقام) ¦ 新的全局 PIN（4 位）
Guardar PIN global ¦ Save global PIN ¦ Salva PIN globale ¦ Enregistrer le PIN global ¦ Globale PIN speichern ¦ Guardar PIN global ¦ Desa el PIN global ¦ Сохранить общий PIN ¦ حفظ رمز PIN العام ¦ 保存全局 PIN
Introduzca 4 dígitos ¦ Enter 4 digits ¦ Inserisci 4 cifre ¦ Saisissez 4 chiffres ¦ 4 Ziffern eingeben ¦ Introduza 4 dígitos ¦ Introdueix 4 dígits ¦ Введите 4 цифры ¦ أدخل 4 أرقام ¦ 请输入 4 位数字
•••• (oculto) ¦ •••• (hidden) ¦ •••• (nascosto) ¦ •••• (masqué) ¦ •••• (verborgen) ¦ •••• (oculto) ¦ •••• (ocult) ¦ •••• (скрыт) ¦ •••• (مخفي) ¦ •••• (已隐藏)
PIN global guardado ¦ Global PIN saved ¦ PIN globale salvato ¦ PIN global enregistré ¦ Globale PIN gespeichert ¦ PIN global guardado ¦ PIN global desat ¦ Общий PIN сохранён ¦ تم حفظ رمز PIN العام ¦ 全局 PIN 已保存
El PIN debe tener 4 dígitos ¦ The PIN must have 4 digits ¦ Il PIN deve avere 4 cifre ¦ Le PIN doit comporter 4 chiffres ¦ Die PIN muss 4 Ziffern haben ¦ O PIN deve ter 4 dígitos ¦ El PIN ha de tenir 4 dígits ¦ PIN должен состоять из 4 цифр ¦ يجب أن يتكون PIN من 4 أرقام ¦ PIN 必须为 4 位数字
Quitar PIN global ¦ Remove global PIN ¦ Rimuovi PIN globale ¦ Supprimer le PIN global ¦ Globale PIN entfernen ¦ Remover PIN global ¦ Treu el PIN global ¦ Удалить общий PIN ¦ إزالة رمز PIN العام ¦ 移除全局 PIN
PIN global eliminado ¦ Global PIN removed ¦ PIN globale rimosso ¦ PIN global supprimé ¦ Globale PIN entfernt ¦ PIN global removido ¦ PIN global eliminat ¦ Общий PIN удалён ¦ تمت إزالة رمز PIN العام ¦ 全局 PIN 已移除
API key TMDB ¦ TMDB API key ¦ Chiave API TMDB ¦ Clé API TMDB ¦ TMDB-API-Schlüssel ¦ Chave API TMDB ¦ Clau API TMDB ¦ Ключ API TMDB ¦ مفتاح TMDB API ¦ TMDB API 密钥
Sin clave · sinopsis ampliada ¦ No key · extended synopsis ¦ Nessuna chiave · trama estesa ¦ Sans clé · synopsis étendu ¦ Kein Schlüssel · erweiterte Inhaltsangabe ¦ Sem chave · sinopse alargada ¦ Sense clau · sinopsi ampliada ¦ Нет ключа · расширенное описание ¦ بدون مفتاح · ملخص موسّع ¦ 无密钥 · 扩展简介
API key de TMDB (themoviedb.org) ¦ TMDB API key (themoviedb.org) ¦ Chiave API di TMDB (themoviedb.org) ¦ Clé API TMDB (themoviedb.org) ¦ TMDB-API-Schlüssel (themoviedb.org) ¦ Chave API do TMDB (themoviedb.org) ¦ Clau API de TMDB (themoviedb.org) ¦ Ключ API TMDB (themoviedb.org) ¦ مفتاح TMDB API (themoviedb.org) ¦ TMDB API 密钥 (themoviedb.org)
API key OMDb ¦ OMDb API key ¦ Chiave API OMDb ¦ Clé API OMDb ¦ OMDb-API-Schlüssel ¦ Chave API OMDb ¦ Clau API OMDb ¦ Ключ API OMDb ¦ مفتاح OMDb API ¦ OMDb API 密钥
Sin clave · respaldo de sinopsis ¦ No key · synopsis fallback ¦ Nessuna chiave · trama di riserva ¦ Sans clé · synopsis de secours ¦ Kein Schlüssel · Ersatz-Inhaltsangabe ¦ Sem chave · sinopse de reserva ¦ Sense clau · sinopsi de reserva ¦ Нет ключа · резервное описание ¦ بدون مفتاح · ملخص احتياطي ¦ 无密钥 · 备用简介
API key de OMDb (omdbapi.com) ¦ OMDb API key (omdbapi.com) ¦ Chiave API di OMDb (omdbapi.com) ¦ Clé API OMDb (omdbapi.com) ¦ OMDb-API-Schlüssel (omdbapi.com) ¦ Chave API do OMDb (omdbapi.com) ¦ Clau API d'OMDb (omdbapi.com) ¦ Ключ API OMDb (omdbapi.com) ¦ مفتاح OMDb API (omdbapi.com) ¦ OMDb API 密钥 (omdbapi.com)
Sinopsis de películas ¦ Movie synopses ¦ Trame dei film ¦ Synopsis des films ¦ Filmbeschreibungen ¦ Sinopses de filmes ¦ Sinopsis de pel·lícules ¦ Описания фильмов ¦ ملخصات الأفلام ¦ 电影简介
URL de actualizaciones ¦ Update URL ¦ URL degli aggiornamenti ¦ URL des mises à jour ¦ Update-URL ¦ URL de atualizações ¦ URL d'actualitzacions ¦ URL обновлений ¦ رابط التحديثات ¦ 更新网址
Base del último Release (termina en /download) ¦ Latest release base (ends in /download) ¦ Base dell'ultima release (termina con /download) ¦ Base de la dernière version (se termine par /download) ¦ Basis des letzten Releases (endet auf /download) ¦ Base da última versão (termina em /download) ¦ Base de l'última versió (acaba en /download) ¦ База последнего релиза (оканчивается на /download) ¦ قاعدة آخر إصدار (تنتهي بـ /download) ¦ 最新版本基址（以 /download 结尾）
Red ¦ Network ¦ Rete ¦ Réseau ¦ Netzwerk ¦ Rede ¦ Xarxa ¦ Сеть ¦ الشبكة ¦ 网络
Probando… ¦ Testing… ¦ Test in corso… ¦ Test en cours… ¦ Test läuft… ¦ A testar… ¦ Provant… ¦ Проверка… ¦ جارٍ الاختبار… ¦ 测试中…
Probar mi conexión ¦ Test my connection ¦ Testa la mia connessione ¦ Tester ma connexion ¦ Meine Verbindung testen ¦ Testar a minha ligação ¦ Prova la meva connexió ¦ Проверить моё соединение ¦ اختبار اتصالي ¦ 测试我的网络
Probando el proveedor… ¦ Testing the provider… ¦ Test del provider in corso… ¦ Test du fournisseur en cours… ¦ Anbieter wird getestet… ¦ A testar o fornecedor… ¦ Provant el proveïdor… ¦ Проверка провайдера… ¦ جارٍ اختبار المزوّد… ¦ 正在测试服务商…
Probar velocidad del proveedor ¦ Test provider speed ¦ Testa la velocità del provider ¦ Tester la vitesse du fournisseur ¦ Anbietergeschwindigkeit testen ¦ Testar velocidade do fornecedor ¦ Prova la velocitat del proveïdor ¦ Проверить скорость провайдера ¦ اختبار سرعة المزوّد ¦ 测试服务商速度
Ping, respuesta, Mbps y parámetros del servidor activo ¦ Ping, response, Mbps and active server parameters ¦ Ping, risposta, Mbps e parametri del server attivo ¦ Ping, réponse, Mbps et paramètres du serveur actif ¦ Ping, Antwort, Mbps und Parameter des aktiven Servers ¦ Ping, resposta, Mbps e parâmetros do servidor ativo ¦ Ping, resposta, Mbps i paràmetres del servidor actiu ¦ Пинг, отклик, Мбит/с и параметры активного сервера ¦ Ping والاستجابة وMbps ومعلمات الخادم النشط ¦ Ping、响应、Mbps 及当前服务器参数
Copiar informe de errores ¦ Copy error report ¦ Copia rapporto errori ¦ Copier le rapport d'erreurs ¦ Fehlerbericht kopieren ¦ Copiar relatório de erros ¦ Copia l'informe d'errors ¦ Скопировать отчёт об ошибках ¦ نسخ تقرير الأخطاء ¦ 复制错误报告
Informe copiado al portapapeles ¦ Report copied to clipboard ¦ Rapporto copiato negli appunti ¦ Rapport copié dans le presse-papiers ¦ Bericht in die Zwischenablage kopiert ¦ Relatório copiado para a área de transferência ¦ Informe copiat al porta-retalls ¦ Отчёт скопирован в буфер обмена ¦ تم نسخ التقرير إلى الحافظة ¦ 报告已复制到剪贴板
No hay informe de errores guardado ¦ No saved error report ¦ Nessun rapporto errori salvato ¦ Aucun rapport d'erreurs enregistré ¦ Kein gespeicherter Fehlerbericht ¦ Nenhum relatório de erros guardado ¦ Cap informe d'errors desat ¦ Сохранённого отчёта об ошибках нет ¦ لا يوجد تقرير أخطاء محفوظ ¦ 没有已保存的错误报告
Versión {0} ¦ Version {0} ¦ Versione {0} ¦ Version {0} ¦ Version {0} ¦ Versão {0} ¦ Versió {0} ¦ Версия {0} ¦ الإصدار {0} ¦ 版本 {0}
Autoría ¦ Authorship ¦ Autore ¦ Auteur ¦ Urheberschaft ¦ Autoria ¦ Autoria ¦ Авторство ¦ التأليف ¦ 作者
Creador Juan Francisco D. ¦ Creator Juan Francisco D. ¦ Creatore Juan Francisco D. ¦ Créateur Juan Francisco D. ¦ Ersteller Juan Francisco D. ¦ Criador Juan Francisco D. ¦ Creador Juan Francisco D. ¦ Создатель Juan Francisco D. ¦ المنشئ Juan Francisco D. ¦ 创建者 Juan Francisco D.
Qué es ¦ What it is ¦ Che cos'è ¦ De quoi s'agit-il ¦ Was es ist ¦ O que é ¦ Què és ¦ Что это ¦ ما هو ¦ 简介
Compatibilidad ¦ Compatibility ¦ Compatibilità ¦ Compatibilité ¦ Kompatibilität ¦ Compatibilidade ¦ Compatibilitat ¦ Совместимость ¦ التوافق ¦ 兼容性
Funciones ¦ Features ¦ Funzioni ¦ Fonctions ¦ Funktionen ¦ Funcionalidades ¦ Funcions ¦ Функции ¦ الميزات ¦ 功能
Aviso legal ¦ Legal notice ¦ Avviso legale ¦ Mentions légales ¦ Rechtlicher Hinweis ¦ Aviso legal ¦ Avís legal ¦ Юридическое уведомление ¦ إشعار قانوني ¦ 法律声明
Contenido incluido ¦ Included content ¦ Contenuti inclusi ¦ Contenu inclus ¦ Enthaltene Inhalte ¦ Conteúdo incluído ¦ Contingut inclòs ¦ Включённый контент ¦ المحتوى المضمّن ¦ 包含内容
Experiencia ¦ Experience ¦ Esperienza ¦ Expérience ¦ Erlebnis ¦ Experiência ¦ Experiència ¦ Впечатления ¦ التجربة ¦ 体验
Dispositivo ¦ Device ¦ Dispositivo ¦ Appareil ¦ Gerät ¦ Dispositivo ¦ Dispositiu ¦ Устройство ¦ الجهاز ¦ 设备
Diagnóstico ¦ Diagnostics ¦ Diagnostica ¦ Diagnostic ¦ Diagnose ¦ Diagnóstico ¦ Diagnòstic ¦ Диагностика ¦ التشخيص ¦ 诊断
Reproductor IPTV para dispositivos compatibles con Android, incluidos Android TV y TV boxes, diseñado para organizar y reproducir listas proporcionadas por el usuario. ¦ IPTV player for Android-compatible devices, including Android TV and TV boxes, designed to organize and play lists provided by the user. ¦ Lettore IPTV per dispositivi compatibili con Android, inclusi Android TV e TV box, progettato per organizzare e riprodurre liste fornite dall'utente. ¦ Lecteur IPTV pour appareils compatibles Android, y compris Android TV et TV box, conçu pour organiser et lire des listes fournies par l'utilisateur. ¦ IPTV-Player für Android-kompatible Geräte, einschließlich Android TV und TV-Boxen, zum Organisieren und Abspielen vom Nutzer bereitgestellter Listen. ¦ Reprodutor IPTV para dispositivos compatíveis com Android, incluindo Android TV e TV boxes, concebido para organizar e reproduzir listas fornecidas pelo utilizador. ¦ Reproductor IPTV per a dispositius compatibles amb Android, inclosos Android TV i TV boxes, dissenyat per organitzar i reproduir llistes proporcionades per l'usuari. ¦ IPTV-плеер для Android-совместимых устройств, включая Android TV и ТВ-приставки, предназначенный для организации и воспроизведения списков, предоставленных пользователем. ¦ مشغّل IPTV للأجهزة المتوافقة مع Android، بما فيها Android TV وصناديق التلفزيون، مصمّم لتنظيم وتشغيل القوائم التي يوفّرها المستخدم. ¦ 适用于兼容 Android 设备（包括 Android TV 和电视盒子）的 IPTV 播放器，用于整理和播放用户提供的列表。
Funciona en Android TV y TV boxes compatibles con Android. No se garantiza el funcionamiento en todos los equipos: depende de la versión de Android, del decodificador de vídeo y de la red. ¦ Works on Android TV and Android-compatible TV boxes. Operation is not guaranteed on every device: it depends on the Android version, the video decoder and the network. ¦ Funziona su Android TV e TV box compatibili con Android. Il funzionamento non è garantito su tutti i dispositivi: dipende dalla versione di Android, dal decodificatore video e dalla rete. ¦ Fonctionne sur Android TV et les TV box compatibles Android. Le fonctionnement n'est pas garanti sur tous les appareils : il dépend de la version d'Android, du décodeur vidéo et du réseau. ¦ Funktioniert auf Android TV und Android-kompatiblen TV-Boxen. Der Betrieb ist nicht auf allen Geräten garantiert: Er hängt von der Android-Version, dem Video-Decoder und dem Netzwerk ab. ¦ Funciona em Android TV e TV boxes compatíveis com Android. Não se garante o funcionamento em todos os equipamentos: depende da versão do Android, do descodificador de vídeo e da rede. ¦ Funciona a Android TV i TV boxes compatibles amb Android. No es garanteix el funcionament en tots els equips: depèn de la versió d'Android, del descodificador de vídeo i de la xarxa. ¦ Работает на Android TV и Android-совместимых ТВ-приставках. Работа на всех устройствах не гарантируется: она зависит от версии Android, видеодекодера и сети. ¦ يعمل على Android TV وصناديق التلفزيون المتوافقة مع Android. لا يُضمن العمل على جميع الأجهزة: فهو يعتمد على إصدار Android ومفكك ترميز الفيديو والشبكة. ¦ 可在 Android TV 和兼容 Android 的电视盒子上运行。不保证在所有设备上都能正常工作：这取决于 Android 版本、视频解码器和网络。
Reproducción, organización de listas, favoritos, EPG, perfiles y controles de reproducción. ¦ Playback, list organization, favorites, EPG, profiles and playback controls. ¦ Riproduzione, organizzazione delle liste, preferiti, EPG, profili e controlli di riproduzione. ¦ Lecture, organisation des listes, favoris, EPG, profils et commandes de lecture. ¦ Wiedergabe, Listenverwaltung, Favoriten, EPG, Profile und Wiedergabesteuerung. ¦ Reprodução, organização de listas, favoritos, EPG, perfis e controlos de reprodução. ¦ Reproducció, organització de llistes, preferits, EPG, perfils i controls de reproducció. ¦ Воспроизведение, организация списков, избранное, EPG, профили и элементы управления воспроизведением. ¦ التشغيل وتنظيم القوائم والمفضلة وEPG والملفات الشخصية وعناصر التحكم في التشغيل. ¦ 播放、列表管理、收藏、EPG、个人资料和播放控制。
UNIQUE TV PLAYER no proporciona, vende, aloja ni distribuye listas IPTV, canales, películas o series. El usuario debe añadir sus propias fuentes y asegurarse de disponer de los derechos y autorizaciones necesarios para acceder a su contenido. ¦ UNIQUE TV PLAYER does not provide, sell, host or distribute IPTV lists, channels, movies or series. Users must add their own sources and make sure they have the rights and authorizations needed to access their content. ¦ UNIQUE TV PLAYER non fornisce, vende, ospita né distribuisce liste IPTV, canali, film o serie. L'utente deve aggiungere le proprie fonti e assicurarsi di disporre dei diritti e delle autorizzazioni necessari per accedere ai relativi contenuti. ¦ UNIQUE TV PLAYER ne fournit, ne vend, n'héberge ni ne distribue de listes IPTV, de chaînes, de films ou de séries. L'utilisateur doit ajouter ses propres sources et s'assurer de disposer des droits et autorisations nécessaires pour accéder à leur contenu. ¦ UNIQUE TV PLAYER stellt keine IPTV-Listen, Sender, Filme oder Serien bereit, verkauft, hostet oder verteilt sie nicht. Nutzer müssen ihre eigenen Quellen hinzufügen und sicherstellen, dass sie über die erforderlichen Rechte und Genehmigungen für den Zugriff auf deren Inhalte verfügen. ¦ UNIQUE TV PLAYER não fornece, vende, aloja nem distribui listas IPTV, canais, filmes ou séries. O utilizador deve adicionar as suas próprias fontes e assegurar-se de que dispõe dos direitos e autorizações necessários para aceder ao respetivo conteúdo. ¦ UNIQUE TV PLAYER no proporciona, ven, allotja ni distribueix llistes IPTV, canals, pel·lícules o sèries. L'usuari ha d'afegir les seves pròpies fonts i assegurar-se de disposar dels drets i autoritzacions necessaris per accedir al seu contingut. ¦ UNIQUE TV PLAYER не предоставляет, не продаёт, не размещает и не распространяет IPTV-списки, каналы, фильмы или сериалы. Пользователь должен добавлять собственные источники и убедиться, что обладает правами и разрешениями, необходимыми для доступа к их содержимому. ¦ لا يوفّر UNIQUE TV PLAYER قوائم IPTV أو القنوات أو الأفلام أو المسلسلات ولا يبيعها ولا يستضيفها ولا يوزّعها. على المستخدم إضافة مصادره الخاصة والتأكد من امتلاكه الحقوق والتراخيص اللازمة للوصول إلى محتواها. ¦ UNIQUE TV PLAYER 不提供、出售、托管或分发 IPTV 列表、频道、电影或剧集。用户必须自行添加来源，并确保拥有访问其内容所需的权利和授权。
La aplicación no incluye canales ni suscripciones. ¦ The app includes no channels or subscriptions. ¦ L'app non include canali né abbonamenti. ¦ L'application n'inclut ni chaînes ni abonnements. ¦ Die App enthält keine Sender oder Abonnements. ¦ A aplicação não inclui canais nem subscrições. ¦ L'aplicació no inclou canals ni subscripcions. ¦ Приложение не содержит каналов и подписок. ¦ لا يتضمن التطبيق قنوات ولا اشتراكات. ¦ 本应用不包含任何频道或订阅。
Una experiencia moderna, personalizable y centrada en el usuario para Android TV. ¦ A modern, customizable, user-focused experience for Android TV. ¦ Un'esperienza moderna, personalizzabile e centrata sull'utente per Android TV. ¦ Une expérience moderne, personnalisable et centrée sur l'utilisateur pour Android TV. ¦ Ein modernes, anpassbares und nutzerorientiertes Erlebnis für Android TV. ¦ Uma experiência moderna, personalizável e centrada no utilizador para Android TV. ¦ Una experiència moderna, personalitzable i centrada en l'usuari per a Android TV. ¦ Современный, настраиваемый и ориентированный на пользователя интерфейс для Android TV. ¦ تجربة حديثة وقابلة للتخصيص تركّز على المستخدم لـ Android TV. ¦ 为 Android TV 打造的现代、可自定义、以用户为中心的体验。
solo TV ¦ TV only ¦ solo TV ¦ TV uniquement ¦ nur TV ¦ só TV ¦ només TV ¦ только ТВ ¦ التلفزيون فقط ¦ 仅电视
solo películas ¦ movies only ¦ solo film ¦ films uniquement ¦ nur Filme ¦ só filmes ¦ només pel·lícules ¦ только фильмы ¦ الأفلام فقط ¦ 仅电影
solo series ¦ series only ¦ solo serie ¦ séries uniquement ¦ nur Serien ¦ só séries ¦ només sèries ¦ только сериалы ¦ المسلسلات فقط ¦ 仅剧集
todo ¦ everything ¦ tutto ¦ tout ¦ alles ¦ tudo ¦ tot ¦ всё ¦ الكل ¦ 全部
Actualizando {0}: {1} ¦ Updating {0}: {1} ¦ Aggiornamento di {0}: {1} ¦ Mise à jour de {0} : {1} ¦ {0} wird aktualisiert: {1} ¦ A atualizar {0}: {1} ¦ Actualitzant {0}: {1} ¦ Обновление {0}: {1} ¦ جارٍ تحديث {0}: {1} ¦ 正在更新 {0}：{1}
CINE Y TELEVISIÓN ¦ MOVIES & TV ¦ CINEMA E TELEVISIONE ¦ CINÉMA ET TÉLÉVISION ¦ KINO & FERNSEHEN ¦ CINEMA E TELEVISÃO ¦ CINEMA I TELEVISIÓ ¦ КИНО И ТВ ¦ السينما والتلفزيون ¦ 电影与电视
Género: {0} ¦ Genre: {0} ¦ Genere: {0} ¦ Genre : {0} ¦ Genre: {0} ¦ Género: {0} ¦ Gènere: {0} ¦ Жанр: {0} ¦ النوع: {0} ¦ 类型：{0}
Acción ¦ Action ¦ Azione ¦ Action ¦ Action ¦ Ação ¦ Acció ¦ Боевик ¦ أكشن ¦ 动作
Aventura ¦ Adventure ¦ Avventura ¦ Aventure ¦ Abenteuer ¦ Aventura ¦ Aventura ¦ Приключения ¦ مغامرة ¦ 冒险
Animación ¦ Animation ¦ Animazione ¦ Animation ¦ Animation ¦ Animação ¦ Animació ¦ Анимация ¦ رسوم متحركة ¦ 动画
Comedia ¦ Comedy ¦ Commedia ¦ Comédie ¦ Komödie ¦ Comédia ¦ Comèdia ¦ Комедия ¦ كوميديا ¦ 喜剧
Crimen ¦ Crime ¦ Crimine ¦ Crime ¦ Krimi ¦ Crime ¦ Crim ¦ Криминал ¦ جريمة ¦ 犯罪
Documental ¦ Documentary ¦ Documentario ¦ Documentaire ¦ Dokumentation ¦ Documentário ¦ Documental ¦ Документальный ¦ وثائقي ¦ 纪录片
Drama ¦ Drama ¦ Drammatico ¦ Drame ¦ Drama ¦ Drama ¦ Drama ¦ Драма ¦ دراما ¦ 剧情
Familia ¦ Family ¦ Famiglia ¦ Famille ¦ Familie ¦ Família ¦ Família ¦ Семейный ¦ عائلي ¦ 家庭
Fantasía ¦ Fantasy ¦ Fantasy ¦ Fantastique ¦ Fantasy ¦ Fantasia ¦ Fantasia ¦ Фэнтези ¦ فانتازيا ¦ 奇幻
Terror ¦ Horror ¦ Horror ¦ Horreur ¦ Horror ¦ Terror ¦ Terror ¦ Ужасы ¦ رعب ¦ 恐怖
Misterio ¦ Mystery ¦ Mistero ¦ Mystère ¦ Mystery ¦ Mistério ¦ Misteri ¦ Детектив ¦ غموض ¦ 悬疑
Música ¦ Music ¦ Musica ¦ Musique ¦ Musik ¦ Música ¦ Música ¦ Музыка ¦ موسيقى ¦ 音乐
Romance ¦ Romance ¦ Romantico ¦ Romance ¦ Liebesfilm ¦ Romance ¦ Romanç ¦ Мелодрама ¦ رومانسي ¦ 爱情
Ciencia ficción ¦ Science fiction ¦ Fantascienza ¦ Science-fiction ¦ Science-Fiction ¦ Ficção científica ¦ Ciència-ficció ¦ Фантастика ¦ خيال علمي ¦ 科幻
Suspense ¦ Thriller ¦ Thriller ¦ Thriller ¦ Thriller ¦ Suspense ¦ Suspens ¦ Триллер ¦ إثارة ¦ 惊悚
Guerra ¦ War ¦ Guerra ¦ Guerre ¦ Krieg ¦ Guerra ¦ Guerra ¦ Военный ¦ حرب ¦ 战争
Western ¦ Western ¦ Western ¦ Western ¦ Western ¦ Faroeste ¦ Western ¦ Вестерн ¦ ويسترن ¦ 西部
Historia ¦ History ¦ Storia ¦ Histoire ¦ Historie ¦ História ¦ Història ¦ История ¦ تاريخ ¦ 历史
Biografía ¦ Biography ¦ Biografia ¦ Biographie ¦ Biografie ¦ Biografia ¦ Biografia ¦ Биография ¦ سيرة ذاتية ¦ 传记
Infantil ¦ Kids ¦ Bambini ¦ Enfants ¦ Kinder ¦ Infantil ¦ Infantil ¦ Детский ¦ أطفال ¦ 儿童
Deportes ¦ Sports ¦ Sport ¦ Sport ¦ Sport ¦ Desporto ¦ Esports ¦ Спорт ¦ رياضة ¦ 体育
Musical ¦ Musical ¦ Musical ¦ Comédie musicale ¦ Musical ¦ Musical ¦ Musical ¦ Мюзикл ¦ موسيقي استعراضي ¦ 音乐剧
Noticias ¦ News ¦ Notizie ¦ Actualités ¦ Nachrichten ¦ Notícias ¦ Notícies ¦ Новости ¦ أخبار ¦ 新闻
Corto ¦ Short ¦ Cortometraggio ¦ Court métrage ¦ Kurzfilm ¦ Curta-metragem ¦ Curtmetratge ¦ Короткометражка ¦ قصير ¦ 短片
Catástrofe ¦ Disaster ¦ Catastrofico ¦ Catastrophe ¦ Katastrophenfilm ¦ Catástrofe ¦ Catàstrofe ¦ Катастрофа ¦ كوارث ¦ 灾难
Elige la lista y qué secciones descargar. Las secciones no elegidas conservan su catálogo actual. ¦ Choose the list and which sections to download. Sections you don't choose keep their current catalog. ¦ Scegli la lista e quali sezioni scaricare. Le sezioni non scelte mantengono il catalogo attuale. ¦ Choisissez la liste et les sections à télécharger. Les sections non choisies conservent leur catalogue actuel. ¦ Wähle die Liste und welche Bereiche heruntergeladen werden. Nicht gewählte Bereiche behalten ihren aktuellen Katalog. ¦ Escolha a lista e as secções a transferir. As secções não escolhidas mantêm o catálogo atual. ¦ Tria la llista i quines seccions baixar. Les seccions no triades conserven el catàleg actual. ¦ Выберите список и разделы для загрузки. Невыбранные разделы сохраняют текущий каталог. ¦ اختر القائمة والأقسام المراد تنزيلها. تحتفظ الأقسام غير المختارة بكتالوجها الحالي. ¦ 选择要下载的列表和分区。未选择的分区保留当前目录。
LISTA ¦ LIST ¦ LISTA ¦ LISTE ¦ LISTE ¦ LISTA ¦ LLISTA ¦ СПИСОК ¦ القائمة ¦ 列表
ALCANCE ¦ SCOPE ¦ AMBITO ¦ PORTÉE ¦ UMFANG ¦ ÂMBITO ¦ ABAST ¦ ОБЛАСТЬ ¦ النطاق ¦ 范围
Añade o guarda una lista primero. ¦ Add or save a list first. ¦ Aggiungi o salva prima una lista. ¦ Ajoutez ou enregistrez d'abord une liste. ¦ Füge zuerst eine Liste hinzu oder speichere sie. ¦ Adicione ou guarde primeiro uma lista. ¦ Afegeix o desa primer una llista. ¦ Сначала добавьте или сохраните список. ¦ أضف قائمة أو احفظها أولًا. ¦ 请先添加或保存一个列表。
TODO · TV + películas + series ¦ ALL · TV + movies + series ¦ TUTTO · TV + film + serie ¦ TOUT · TV + films + séries ¦ ALLES · TV + Filme + Serien ¦ TUDO · TV + filmes + séries ¦ TOT · TV + pel·lícules + sèries ¦ ВСЁ · ТВ + фильмы + сериалы ¦ الكل · التلفزيون + الأفلام + المسلسلات ¦ 全部 · 电视 + 电影 + 剧集
SOLO TV ¦ TV ONLY ¦ SOLO TV ¦ TV UNIQUEMENT ¦ NUR TV ¦ SÓ TV ¦ NOMÉS TV ¦ ТОЛЬКО ТВ ¦ التلفزيون فقط ¦ 仅电视
SOLO PELÍCULAS ¦ MOVIES ONLY ¦ SOLO FILM ¦ FILMS UNIQUEMENT ¦ NUR FILME ¦ SÓ FILMES ¦ NOMÉS PEL·LÍCULES ¦ ТОЛЬКО ФИЛЬМЫ ¦ الأفلام فقط ¦ 仅电影
SOLO SERIES ¦ SERIES ONLY ¦ SOLO SERIE ¦ SÉRIES UNIQUEMENT ¦ NUR SERIEN ¦ SÓ SÉRIES ¦ NOMÉS SÈRIES ¦ ТОЛЬКО СЕРИАЛЫ ¦ المسلسلات فقط ¦ 仅剧集
Este portal MAG solo ofrece TV en vivo. ¦ This MAG portal only offers live TV. ¦ Questo portale MAG offre solo TV in diretta. ¦ Ce portail MAG ne propose que la TV en direct. ¦ Dieses MAG-Portal bietet nur Live-TV. ¦ Este portal MAG só oferece TV em direto. ¦ Aquest portal MAG només ofereix TV en directe. ¦ Этот портал MAG предлагает только ТВ в прямом эфире. ¦ تقدم بوابة MAG هذه التلفزيون المباشر فقط. ¦ 此 MAG 门户仅提供电视直播。
Descarga las tres secciones ¦ Downloads all three sections ¦ Scarica le tre sezioni ¦ Télécharge les trois sections ¦ Lädt alle drei Bereiche herunter ¦ Transfere as três secções ¦ Baixa les tres seccions ¦ Загружает все три раздела ¦ ينزّل الأقسام الثلاثة ¦ 下载全部三个分区
Canales en vivo; películas y series no se tocan ¦ Live channels; movies and series are not touched ¦ Canali in diretta; film e serie non vengono toccati ¦ Chaînes en direct ; films et séries intacts ¦ Live-Sender; Filme und Serien bleiben unberührt ¦ Canais em direto; filmes e séries não são alterados ¦ Canals en directe; pel·lícules i sèries no es toquen ¦ Прямой эфир; фильмы и сериалы не затрагиваются ¦ القنوات المباشرة؛ لا تتأثر الأفلام والمسلسلات ¦ 直播频道；电影和剧集不受影响
El portal MAG no ofrece VOD ¦ The MAG portal has no VOD ¦ Il portale MAG non offre VOD ¦ Le portail MAG n'offre pas de VOD ¦ Das MAG-Portal bietet kein VOD ¦ O portal MAG não oferece VOD ¦ El portal MAG no ofereix VOD ¦ Портал MAG не предлагает VOD ¦ لا توفّر بوابة MAG محتوى VOD ¦ MAG 门户不提供点播
TV y series no se tocan ¦ TV and series are not touched ¦ TV e serie non vengono toccate ¦ TV et séries intactes ¦ TV und Serien bleiben unberührt ¦ TV e séries não são alteradas ¦ TV i sèries no es toquen ¦ ТВ и сериалы не затрагиваются ¦ لا يتأثر التلفزيون والمسلسلات ¦ 电视和剧集不受影响
El portal MAG no ofrece series ¦ The MAG portal has no series ¦ Il portale MAG non offre serie ¦ Le portail MAG n'offre pas de séries ¦ Das MAG-Portal bietet keine Serien ¦ O portal MAG não oferece séries ¦ El portal MAG no ofereix sèries ¦ Портал MAG не предлагает сериалы ¦ لا توفّر بوابة MAG مسلسلات ¦ MAG 门户不提供剧集
TV y películas no se tocan ¦ TV and movies are not touched ¦ TV e film non vengono toccati ¦ TV et films intacts ¦ TV und Filme bleiben unberührt ¦ TV e filmes não são alterados ¦ TV i pel·lícules no es toquen ¦ ТВ и фильмы не затрагиваются ¦ لا يتأثر التلفزيون والأفلام ¦ 电视和电影不受影响
Salir ¦ Exit ¦ Esci ¦ Quitter ¦ Beenden ¦ Sair ¦ Surt ¦ Выйти ¦ خروج ¦ 退出
¿Salir de UNIQUE TV PLAYER? ¦ Exit UNIQUE TV PLAYER? ¦ Uscire da UNIQUE TV PLAYER? ¦ Quitter UNIQUE TV PLAYER ? ¦ UNIQUE TV PLAYER beenden? ¦ Sair do UNIQUE TV PLAYER? ¦ Sortir d'UNIQUE TV PLAYER? ¦ Выйти из UNIQUE TV PLAYER? ¦ الخروج من UNIQUE TV PLAYER؟ ¦ 退出 UNIQUE TV PLAYER？
Se guardará el progreso de reproducción. ¦ Your playback progress will be saved. ¦ I progressi di riproduzione verranno salvati. ¦ Votre progression de lecture sera enregistrée. ¦ Dein Wiedergabefortschritt wird gespeichert. ¦ O progresso de reprodução será guardado. ¦ Es desarà el progrés de reproducció. ¦ Прогресс воспроизведения будет сохранён. ¦ سيتم حفظ تقدم التشغيل. ¦ 将保存播放进度。
Añade una API key de TMDB u OMDb en Ajustes → Otro para ampliar la sinopsis. ¦ Add a TMDB or OMDb API key in Settings → Other to extend the synopsis. ¦ Aggiungi una chiave API di TMDB o OMDb in Impostazioni → Altro per ampliare la trama. ¦ Ajoutez une clé API TMDB ou OMDb dans Réglages → Autre pour enrichir le synopsis. ¦ Füge in Einstellungen → Sonstiges einen TMDB- oder OMDb-API-Schlüssel hinzu, um die Inhaltsangabe zu erweitern. ¦ Adicione uma chave API do TMDB ou OMDb em Configurações → Outro para ampliar a sinopse. ¦ Afegeix una clau API de TMDB o OMDb a Configuració → Altres per ampliar la sinopsi. ¦ Добавьте ключ API TMDB или OMDb в Настройки → Другое, чтобы расширить описание. ¦ أضف مفتاح API لـ TMDB أو OMDb في الإعدادات ← أخرى لتوسيع الملخص. ¦ 在 设置 → 其他 中添加 TMDB 或 OMDb API 密钥以扩展简介。
◀ ▶ elegir   ·   OK aceptar   ·   ▲ ▼ leer sinopsis   ·   ATRÁS cerrar ¦ ◀ ▶ select   ·   OK accept   ·   ▲ ▼ read synopsis   ·   BACK close ¦ ◀ ▶ scegli   ·   OK conferma   ·   ▲ ▼ leggi trama   ·   INDIETRO chiudi ¦ ◀ ▶ choisir   ·   OK valider   ·   ▲ ▼ lire le synopsis   ·   RETOUR fermer ¦ ◀ ▶ wählen   ·   OK bestätigen   ·   ▲ ▼ Inhalt lesen   ·   ZURÜCK schließen ¦ ◀ ▶ escolher   ·   OK aceitar   ·   ▲ ▼ ler sinopse   ·   VOLTAR fechar ¦ ◀ ▶ tria   ·   OK accepta   ·   ▲ ▼ llegeix la sinopsi   ·   ENRERE tanca ¦ ◀ ▶ выбор   ·   OK принять   ·   ▲ ▼ читать описание   ·   НАЗАД закрыть ¦ ◀ ▶ اختيار   ·   OK قبول   ·   ▲ ▼ قراءة الملخص   ·   رجوع للإغلاق ¦ ◀ ▶ 选择   ·   OK 确认   ·   ▲ ▼ 阅读简介   ·   返回 关闭
MENÚ RÁPIDO — Click derecho ¦ QUICK MENU — Right click ¦ MENU RAPIDO — Clic destro ¦ MENU RAPIDE — Clic droit ¦ SCHNELLMENÜ — Rechtsklick ¦ MENU RÁPIDO — Clique direito ¦ MENÚ RÀPID — Clic dret ¦ БЫСТРОЕ МЕНЮ — Правый клик ¦ القائمة السريعة — النقر الأيمن ¦ 快捷菜单 — 右键
Modo ahorro OLED — mueve el mouse para despertar ¦ OLED saver mode — move the mouse to wake up ¦ Modalità risparmio OLED — muovi il mouse per riattivare ¦ Mode économiseur OLED — bougez la souris pour réveiller ¦ OLED-Schonmodus — Maus bewegen zum Aufwecken ¦ Modo de poupança OLED — mova o rato para acordar ¦ Mode estalvi OLED — mou el ratolí per despertar ¦ Режим защиты OLED — подвигайте мышью, чтобы включить экран ¦ وضع توفير OLED — حرّك الفأرة للإيقاظ ¦ OLED 省电模式 — 移动鼠标唤醒
Licencia ¦ License ¦ Licenza ¦ Licence ¦ Lizenz ¦ Licença ¦ Llicència ¦ Лицензия ¦ الترخيص ¦ 许可证
Pro activo ¦ Pro active ¦ Pro attivo ¦ Pro actif ¦ Pro aktiv ¦ Pro ativo ¦ Pro actiu ¦ Pro активен ¦ Pro مفعّل ¦ Pro 已激活
Prueba: quedan {0} h ¦ Trial: {0} h left ¦ Prova: {0} h rimaste ¦ Essai : {0} h restantes ¦ Testversion: noch {0} Std. ¦ Teste: {0} h restantes ¦ Prova: queden {0} h ¦ Пробный период: осталось часов: {0} ¦ التجربة: بقي {0} ساعة ¦ 试用期：剩余 {0} 小时
Tu prueba de 48 horas ha terminado ¦ Your 48-hour trial has ended ¦ La tua prova di 48 ore è terminata ¦ Votre essai de 48 heures est terminé ¦ Deine 48-Stunden-Testversion ist abgelaufen ¦ Seu teste de 48 horas terminou ¦ La teva prova de 48 hores ha acabat ¦ Пробный период (48 часов) завершён ¦ انتهت تجربة الـ 48 ساعة ¦ 48 小时试用期已结束
19,99 € · pago único, para siempre ¦ €19.99 · one-time payment, forever ¦ 19,99 € · pagamento unico, per sempre ¦ 19,99 € · paiement unique, à vie ¦ 19,99 € · einmalige Zahlung, für immer ¦ 19,99 € · pagamento único, para sempre ¦ 19,99 € · pagament únic, per sempre ¦ 19,99 € · разовая оплата, навсегда ¦ 19.99 € · دفعة واحدة، للأبد ¦ €19.99 · 一次性付费，永久使用
Pro desbloquea perfiles, grabaciones y multivista. La reproducción sigue disponible en modo básico. ¦ Pro unlocks profiles, recordings and multiview. Playback stays available in basic mode. ¦ Pro sblocca profili, registrazioni e multivista. La riproduzione resta disponibile in modalità base. ¦ Pro débloque profils, enregistrements et multivue. La lecture reste disponible en mode basique. ¦ Pro schaltet Profile, Aufnahmen und Mehrfachansicht frei. Die Wiedergabe bleibt im Basismodus verfügbar. ¦ O Pro desbloqueia perfis, gravações e multivisualização. A reprodução continua disponível no modo básico. ¦ El Pro desbloqueja perfils, gravacions i multivista. La reproducció segueix disponible en mode bàsic. ¦ Pro открывает профили, записи и мультиэкран. Воспроизведение остаётся доступным в базовом режиме. ¦ يفتح Pro الملفات والتسجيلات والعرض المتعدد. يبقى التشغيل متاحًا في الوضع الأساسي. ¦ Pro 解锁个人资料、录制和多画面。基础模式下仍可播放。
Comprar Pro ¦ Buy Pro ¦ Acquista Pro ¦ Acheter Pro ¦ Pro kaufen ¦ Comprar Pro ¦ Compra Pro ¦ Купить Pro ¦ شراء Pro ¦ 购买 Pro
Ya tengo licencia ¦ I already have a license ¦ Ho già una licenza ¦ J'ai déjà une licence ¦ Ich habe bereits eine Lizenz ¦ Já tenho uma licença ¦ Ja tinc llicència ¦ У меня уже есть лицензия ¦ لديّ ترخيص بالفعل ¦ 我已有许可证
Código de licencia ¦ License code ¦ Codice di licenza ¦ Code de licence ¦ Lizenzcode ¦ Código de licença ¦ Codi de llicència ¦ Код лицензии ¦ رمز الترخيص ¦ 许可证代码
Pegar ¦ Paste ¦ Incolla ¦ Coller ¦ Einfügen ¦ Colar ¦ Enganxa ¦ Вставить ¦ لصق ¦ 粘贴
Teclado ¦ Keyboard ¦ Tastiera ¦ Clavier ¦ Tastatur ¦ Teclado ¦ Teclat ¦ Клавиатура ¦ لوحة المفاتيح ¦ 键盘
Activar ¦ Activate ¦ Attiva ¦ Activer ¦ Aktivieren ¦ Ativar ¦ Activa ¦ Активировать ¦ تفعيل ¦ 激活
¡Licencia Pro activada! ¦ Pro license activated! ¦ Licenza Pro attivata! ¦ Licence Pro activée ! ¦ Pro-Lizenz aktiviert! ¦ Licença Pro ativada! ¦ Llicència Pro activada! ¦ Лицензия Pro активирована! ¦ تم تفعيل ترخيص Pro! ¦ Pro 许可证已激活！
Licencia no válida ¦ Invalid license ¦ Licenza non valida ¦ Licence non valide ¦ Ungültige Lizenz ¦ Licença inválida ¦ Llicència no vàlida ¦ Недействительная лицензия ¦ ترخيص غير صالح ¦ 许可证无效
Cargar licencia desde archivo (USB) ¦ Load license from file (USB) ¦ Carica licenza da file (USB) ¦ Charger la licence depuis un fichier (USB) ¦ Lizenz aus Datei laden (USB) ¦ Carregar licença de arquivo (USB) ¦ Carrega la llicència des d'un fitxer (USB) ¦ Загрузить лицензию из файла (USB) ¦ تحميل الترخيص من ملف (USB) ¦ 从文件加载许可证（USB）
Teclado de TV ¦ TV keyboard ¦ Tastiera TV ¦ Clavier TV ¦ TV-Tastatur ¦ Teclado de TV ¦ Teclat de TV ¦ Клавиатура ТВ ¦ لوحة مفاتيح التلفاز ¦ 电视键盘
Perfiles es una función Pro ¦ Profiles is a Pro feature ¦ I profili sono una funzione Pro ¦ Les profils sont une fonction Pro ¦ Profile sind eine Pro-Funktion ¦ Perfis é uma função Pro ¦ Els perfils són una funció Pro ¦ Профили — функция Pro ¦ الملفات ميزة Pro ¦ 个人资料是 Pro 功能
Grabaciones es una función Pro ¦ Recordings is a Pro feature ¦ Le registrazioni sono una funzione Pro ¦ Les enregistrements sont une fonction Pro ¦ Aufnahmen sind eine Pro-Funktion ¦ Gravações é uma função Pro ¦ Les gravacions són una funció Pro ¦ Записи — функция Pro ¦ التسجيلات ميزة Pro ¦ 录制是 Pro 功能
Multivista es una función Pro ¦ Multiview is a Pro feature ¦ Il multivista è una funzione Pro ¦ La multivue est une fonction Pro ¦ Mehrfachansicht ist eine Pro-Funktion ¦ Multivisualização é uma função Pro ¦ El multivista és una funció Pro ¦ Мультиэкран — функция Pro ¦ العرض المتعدد ميزة Pro ¦ 多画面是 Pro 功能
Prueba terminada · Desbloquear Pro ¦ Trial ended · Unlock Pro ¦ Prova terminata · Sblocca Pro ¦ Essai terminé · Débloquer Pro ¦ Testversion beendet · Pro freischalten ¦ Teste terminado · Desbloquear Pro ¦ Prova acabada · Desbloqueja Pro ¦ Пробный период завершён · Открыть Pro ¦ انتهت التجربة · افتح Pro ¦ 试用已结束 · 解锁 Pro
No se pudo leer el archivo ¦ Could not read the file ¦ Impossibile leggere il file ¦ Impossible de lire le fichier ¦ Datei konnte nicht gelesen werden ¦ Não foi possível ler o arquivo ¦ No s'ha pogut llegir el fitxer ¦ Не удалось прочитать файл ¦ تعذّرت قراءة الملف ¦ 无法读取文件

"""

PH = re.compile(r"\{\d+\}")

def parse():
    rows = []
    seen = set()
    for n, line in enumerate(DATA.strip("\n").split("\n"), 1):
        if not line.strip():
            continue
        parts = [p.strip() for p in line.split(" ¦ ")]
        if len(parts) != 10:
            sys.exit(f"línea {n}: {len(parts)} columnas (esperadas 10): {line[:70]}")
        es = parts[0]
        if es in seen:
            sys.exit(f"clave duplicada: {es!r}")
        seen.add(es)
        want = sorted(PH.findall(es))
        for lang, txt in zip(LANGS, parts[1:]):
            if not txt:
                sys.exit(f"vacío: {es!r} / {lang}")
            if sorted(PH.findall(txt)) != want:
                sys.exit(f"huecos distintos en {es!r} / {lang}: {txt!r}")
        rows.append(parts)
    return rows

def kt(s):
    out = []
    i = 0
    while i < len(s):
        c = s[i]
        if c == "\\" and i + 1 < len(s) and s[i + 1] == "n":
            out.append("\\n"); i += 2; continue
        if c == "\\":
            out.append("\\\\")
        elif c == '"':
            out.append('\\"')
        elif c == "$":
            out.append("\\$")
        else:
            out.append(c)
        i += 1
    return '"' + "".join(out) + '"'

def main(path):
    rows = parse()
    lines = []
    lines.append("package com.jyan.nebulatv.util")
    lines.append("")
    lines.append("/**")
    lines.append(" * Traducciones añadidas en la 1.10.3: Ajustes (todas las categorías), gestor de grupos,")
    lines.append(" * cabecera de orden de Películas/Series y ficha de detalle.")
    lines.append(" *")
    lines.append(" * La clave es el texto en español. Las claves con {0}, {1}… son plantillas: se usan con")
    lines.append(" * [trf], que traduce la plantilla y luego rellena los huecos (los datos del usuario —nombres")
    lines.append(" * de listas, grupos, películas— NUNCA se traducen).")
    lines.append(" * Orden de columnas de t(): en, it, fr, de, pt, ca, ru, ar, zh.")
    lines.append(" * Fichero GENERADO por tools/gen_strings.py: edita la tabla de allí, no este fichero.")
    lines.append(" */")
    lines.append("internal object MoreTranslations {")
    lines.append('    private val langs = listOf("en", "it", "fr", "de", "pt", "ca", "ru", "ar", "zh")')
    lines.append("")
    lines.append("    private fun t(es: String, vararg tr: String): List<Triple<String, String, String>> =")
    lines.append("        langs.mapIndexed { i, lang -> Triple(lang, es, tr[i]) }")
    lines.append("")
    # Trozos de 40 filas: evita un inicializador gigante (límite de 64 KB de bytecode por método).
    CH = 40
    chunks = [rows[i:i + CH] for i in range(0, len(rows), CH)]
    for n, chunk in enumerate(chunks, 1):
        lines.append(f"    private fun part{n}(): List<Triple<String, String, String>> = buildList {{")
        for parts in chunk:
            args = ", ".join(kt(x) for x in parts)
            lines.append(f"        addAll(t({args}))")
        lines.append("    }")
        lines.append("")
    joined = " + ".join(f"part{n}()" for n in range(1, len(chunks) + 1))
    lines.append(f"    val entries: List<Triple<String, String, String>> by lazy {{ {joined} }}")
    lines.append("}")
    lines.append("")
    open(path, "w", encoding="utf-8").write("\n".join(lines))
    print(f"{len(rows)} claves × {len(LANGS)} idiomas -> {path}")

if __name__ == "__main__":
    main(sys.argv[1])
