# Unique IPTV Player 1.10.9 (`versionCode 26`)

Mismo paquete (`com.jyan.nebulatv`): se instala ENCIMA de la 1.10.8 si la firma es la misma.

## Cambios
1. **Selección sin deslumbramiento:** el relleno blanco pasa a gris (`Oled.SelectFill`) con borde gris claro, y se
   quita el resplandor hacia abajo. Afecta a la barra lateral, fichas de película y serie, reproductor, listados,
   categorías, guía, Ajustes y los botones con foco o ratón encima.
2. **Listas y cuentas con mando:** ▲/▼ recorren pestañas, casillas, botones y listas guardadas. Las casillas ya no
   retienen las flechas ni tienen un doble foco.
3. **Formulario vacío:** no se rellena con credenciales anteriores; al guardar o pulsar «Nueva» se vacía.
   Cada lista guardada conserva sus datos (se ven solo al pulsar «Editar»). No se guarda una lista incompleta.
4. **M3U:** se acepta la dirección sin `http://`; segundo intento identificándose como VLC si el servidor rechaza la
   petición; y si un enlace `get.php?username=…&password=…` falla, se carga la misma cuenta por Xtream Codes
   (la lista queda como Xtream y se avisa).

## Comprobar en el dispositivo (ningún test lo sustituye)
1. Recorre la barra lateral, una ficha de película y el reproductor: resalte gris, visible a distancia, sin brillo.
2. Ajustes → Listas → Añadir: solo con el mando, baja desde las pestañas hasta la última lista guardada y vuelve a subir.
   Si al entrar en una casilla se abre el teclado de Android, ciérralo con ATRÁS y sigue con las flechas.
3. Guarda una lista: las casillas quedan vacías. Sal y vuelve a entrar: siguen vacías.
4. Añade la lista M3U que fallaba. Si vuelve a fallar, anota el mensaje exacto en pantalla.
5. Tras instalar encima, las listas y favoritos anteriores siguen ahí.
