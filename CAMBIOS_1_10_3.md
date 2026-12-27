# Unique IPTV Player 1.10.3 (`versionCode 20`) — cambios

Misma app y mismo paquete (`com.jyan.nebulatv`): se instala ENCIMA de la 1.10.2 sin desinstalar, así que
se conservan listas, credenciales, favoritos y progreso.

## Qué se ha implementado

### 1. Idioma de Ajustes
Antes casi nada de Ajustes pasaba por la traducción (solo ~45 textos del menú). Ahora:
- Todas las filas de **todas las categorías** de Ajustes (General, Listas, EPG, Apariencia, Reproducción,
  Mando, Control parental, Otro, Acerca de) se traducen **al pintarse** (`SettingsScreen`: `tr(row.title)`
  y `tr(row.value)`), en los 9 idiomas: en, it, fr, de, pt, ca, ru, ar, zh.
- Los textos con números o nombres usan plantillas (`trf("{0} visibles · {1} ocultos", …)`): se traduce la
  plantilla y se rellenan los datos. **Los nombres de listas, grupos y películas nunca se traducen**
  (`SRow.rawTitle = true`).
- También salen en el idioma elegido los avisos (toasts), el diálogo «Elegir lista y secciones», la ficha de
  la película/serie, el diálogo de salir y el menú de acciones de las cartulinas.
- Tabla nueva: `util/StringsMore.kt` (GENERADO por `tools/gen_strings.py`; edita la tabla de ese script, no el .kt).

### 2. Cabecera del listado de películas y series
«ORDEN», «Orden de lista», «Nombre» y «Añadidos» salen en el idioma elegido (EN: SORT · List order · Name ·
Recently added). Lo mismo los mensajes de listado vacío/cargando, la barra de categorías y el menú de orden.

### 3. Gestionar grupos: visibles y ocultos
- En **Ajustes → General**, las tres filas «Gestionar grupos de TV / películas / series» muestran
  **«N visibles · M ocultos»** (antes solo «M ocultos»).
- Dentro del gestor, la cabecera y cada lista (si hay 2+ listas) también muestran visibles y ocultos.
- Con 2+ listas se cuenta por lista (clave `idLista::grupo`), igual que el gestor. Lógica pura y probada:
  `GroupFilter.countVisibleHidden`.

### 4. Género bajo cada cartulina de película
- La cartulina muestra: **nombre · año/duración/calidad · GÉNERO** (en su propia línea, en color, ya no se
  corta al final de la línea del año). El género sale en el idioma de la interfaz (Terror/Horror/Horreur/…;
  `util/GenreNames.kt`); una etiqueta desconocida se muestra tal cual.
- **Por qué antes no salía:** el listado de un proveedor Xtream casi nunca trae el género; solo lo da la
  ficha completa (`get_vod_info`). Ahora, para las cartulinas **que se ven en pantalla** y no traen género,
  se pide en segundo plano **una consulta ligera cada 250 ms** (solo películas Xtream; sin TMDB/OMDb), se
  cancela si haces scroll, se hace **una sola vez por película** y el resultado se **guarda en la base SIN
  recargar el listado** (`saveVodGenreQuietly` no llama a `catalogChanged()`): sin parpadeo ni saltos de
  posición. La línea del género tiene altura reservada para que la cuadrícula no cambie de tamaño al llegar el dato.
- **Nunca se inventa un género:** si el proveedor no lo da, la línea queda vacía.
- El **idioma** de la película no se ha tocado: sigue saliendo como siempre dentro del nombre cuando el
  proveedor lo incluye («EN - Título»).

### 5. Icono dorado
- **Barra principal (arriba a la izquierda):** ahora se ve el **icono dorado** (imagen `logo_unique.png`,
  componente `BrandLogoAuto`, 52/76/92 dp según la altura de pantalla) en lugar de solo el texto. También en el
  menú lateral desplegable y en la cabecera de Inicio (sustituye a la «N» antigua).
- **Icono de la app al instalarla:** rehecho con el mismo diseño — icono adaptativo a sangre (degradado oscuro
  `ic_launcher_bg` + logo dorado centrado, se ve bien con máscara circular o cuadrada), **versión monocroma**
  para los iconos temáticos de Android 13+, e iconos clásicos regenerados en todas las densidades.
  Si el lanzador muestra el icono viejo tras actualizar, es su caché: reinicia el lanzador o el equipo.

## Pruebas JVM nuevas
`V1103I18nGenreTest` (10 pruebas): textos clave traducidos a los 9 idiomas, tabla completa (9 idiomas, sin
vacíos, mismos huecos `{n}`), `trf` no traduce datos, géneros localizados, contador visibles/ocultos, Ajustes y
catálogo pasan por `tr()`, el género se guarda sin recargar el listado, y recursos del icono presentes.
Además se actualizó la prueba de versión a 1.10.3 / 20.

## Lo que NO está hecho (dicho con claridad)
- **No se ha compilado ni ejecutado aquí** (no hay SDK de Android ni red en el entorno donde se escribió).
  El código se revisó a mano y con un comprobador de llaves/paréntesis, pero **puede haber errores de
  compilación**: opencode debe compilar y corregir con cambios mínimos.
- **Otras pantallas siguen con textos en español sin traducir** (unos 50 literales): TV en vivo, Login, reproductor,
  perfiles, grabaciones, buscador, favoritos, guía EPG y multivista. Lista exacta con
  `python3 tools/auditar_idiomas.py -v`. Siguiente paso natural si lo quieres.
- Las líneas de diagnóstico de «Probar mi conexión / velocidad del proveedor» (valoración, Mbps, ms) siguen en español.
- El género solo se completa para proveedores **Xtream**; M3U depende de `tvg-genre`/grupo.

## Comprobar en el dispositivo (obligatorio; ningún test lo sustituye)
1. **Idioma:** Ajustes → General → Idioma → English. Recorre TODAS las categorías de Ajustes: nada en español
   (salvo nombres de tus listas/grupos y las líneas de diagnóstico). Repite con Deutsch y العربية.
2. **Películas:** arriba del listado debe verse SORT · List order · Name · Recently added (en inglés).
3. **Grupos:** Ajustes → General: «N visibles · M ocultos» en TV, películas y series. Oculta un grupo, vuelve
   atrás y comprueba que visibles baja en 1 y ocultos sube en 1.
4. **Género:** abre Películas con una lista Xtream. Los géneros van apareciendo bajo las cartulinas visibles
   (1–3 s, a razón de ~4 por segundo). Haz scroll: el listado no debe parpadear ni saltar. Cambia el idioma y
   comprueba que «Terror/Horror» cambia con él.
5. **Icono:** barra izquierda con el icono dorado; en el lanzador del equipo, el icono nuevo.
6. **Actualización:** tras instalar encima, las listas y credenciales siguen ahí.
