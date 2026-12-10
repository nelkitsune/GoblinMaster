# Documentación legal: investigación y estado

Informe de la Fase 7 de la auditoría (2026-12-05). **No es asesoramiento legal**: son borradores y un relevamiento para que los revise un abogado antes de publicar el sitio.

Los documentos están en `globinMasterFront/content/legal/es/` y se publican en `/legal/<documento>`:

| Documento | Ruta |
|---|---|
| Términos y condiciones | `/legal/terminos` |
| Política de privacidad | `/legal/privacidad` |
| Política de cookies | `/legal/cookies` |
| Propiedad intelectual y licencias | `/legal/propiedad-intelectual` |
| Normas de la comunidad | `/legal/normas-comunidad` |
| Eliminación de la cuenta | `/legal/eliminacion-cuenta` |

Cada documento lleva su fecha y versión, la normativa usada, los datos pendientes como `[COMPLETAR: …]` (resaltados en la página) y las dudas para el abogado en bloques `> [!REVISAR]` (se muestran como "Revisar con un abogado"). Mientras quede algún `[COMPLETAR]`, la página muestra el aviso "Borrador pendiente de revisión legal".

**No se agregó un aviso legal aparte:** los datos del titular van en los términos. Tampoco se tradujo al inglés: conviene hacerlo después de la revisión, para no traducir dos veces. En inglés, la página avisa que el documento está solo en español.

## 1. Bloqueantes antes de publicar

| # | Bloqueante | Quién | Dónde |
|---|---|---|---|
| L1 | Completar los datos del titular: nombre o razón social, CUIT, domicilio y email de contacto. No se inventó ninguno | Usuario | Todos los documentos (`[COMPLETAR]`) |
| L2 | Revisión de un abogado de los seis documentos (en especial las notas `[!REVISAR]`) | Abogado | Todos |
| L3 | **Sección 15 de la OGL incompleta.** Hay que agregar el aviso de copyright de cada uno de los 124 libros fuente (ver la sección 6) | Usuario | `propiedad-intelectual.md` y `seed/ATTRIBUTION.md` |
| L4 | Inscribir al responsable y la base de usuarios en el Registro Nacional de Bases de Datos Personales (AAIP) | Usuario | `privacidad.md` |
| L5 | Elegir proveedor de alojamiento y revisar las transferencias internacionales (Cloudinary y alojamiento, probablemente en Estados Unidos) | Usuario + abogado | `privacidad.md` |
| L6 | **Si el sitio pasa a cobrar** (suscripción, contenido pago): la Community Use Policy de Paizo deja de aplicarse y hace falta una licencia comercial de Paizo, además del botón de arrepentimiento y el botón de baja (Disposición 954/2025). Donaciones, publicidad web y patrocinios identificados **no** son bloqueantes, con las condiciones de la sección 11 | Usuario | `propiedad-intelectual.md`, `terminos.md` |

## 2. Protección de datos personales (Argentina)

| Tema | Conclusión | Fuente |
|---|---|---|
| Norma aplicable | Ley 25.326 y su Decreto reglamentario 1558/2001. Autoridad de control: la AAIP | [AAIP](https://www.argentina.gob.ar/aaip/datospersonales) |
| Registro de la base | El art. 21 obliga a inscribir las bases de datos privadas. El trámite es a distancia, en dos pasos (primero el responsable, después cada base), gratuito y sin vencimiento. La AAIP puede multar a quien no esté inscripto | [Registrar bases privadas (AAIP)](https://argentina.gob.ar/aaip/datospersonales/registrar-bases-privadas), [Trámites del Registro](https://www.argentina.gob.ar/aaip/datospersonales/tramites) |
| Leyendas de la Disposición 10/2008 | La disposición que exigía la leyenda del derecho de acceso y la de la autoridad de control **fue derogada** por la AAIP. Se mantienen en la política como buena práctica | [Marval: derecho de acceso](https://www.marval.com/publicacion/proteccion-de-datos-personales---derecho-de-acceso-5489), [Boletín Oficial](https://www.boletinoficial.gob.ar/detalleAviso/primera/179914/20180309) |
| Plazos de respuesta | Acceso: 10 días corridos (art. 14). Rectificación y supresión: 5 días hábiles (art. 16) | Ley 25.326 |
| Transferencia internacional | Solo a países adecuados o con garantías: cláusulas modelo de la Disposición 60-E/2016 o de la Resolución 198/2023 | [Transferencias internacionales (AAIP)](https://argentina.gob.ar/aaip/datospersonales/transferencias-internacionales), [Disposición 60-E/2016](https://www.argentina.gob.ar/normativa/nacional/267922/texto) |
| RGPD | Se aplica fuera de la Unión Europea si se ofrecen servicios a personas en la Unión o se monitorea su comportamiento (art. 3.2). Goblin Master no rastrea, y el servicio no apunta en especial a la Unión. Queda para el abogado si estar en español alcanza para considerar que apunta a España | RGPD, art. 3.2 |

**Qué datos trata la app**, verificado en el código:
- **Cuenta:** usuario, email, *hash* BCrypt de la contraseña, idioma, código de usuario, fechas de alta y de baja, y versión y fecha de aceptación de los términos.
- **Perfil (opcional):** biografía y avatar en Cloudinary.
- **Contenido:** campañas, personajes, registro de XP y contenido casero.
- **IP:** solo en la memoria del límite de intentos, por hasta 1 hora.
- **Lo que no hace:** analítica, publicidad, envío de emails ni recuperación de contraseña.
- **Quién ve qué:** los demás miembros ven el usuario, el rol y la fecha de ingreso, pero no el email.

## 3. Consumo y comercio electrónico

| Tema | Conclusión | Fuente |
|---|---|---|
| Relación de consumo | La Ley 24.240 (art. 1) alcanza también la adquisición a título gratuito. Los términos se escribieron como contrato de consumo: sin cláusulas que limiten la responsabilidad de forma abusiva (art. 37) ni jurisdicción impuesta | Ley 24.240; Código Civil y Comercial, arts. 984–989 y 1092–1116 |
| Botón de arrepentimiento y botón de baja | La **Disposición 954/2025** de la Subsecretaría de Defensa del Consumidor y Lealtad Comercial (septiembre de 2025) derogó las resoluciones 424/2020 y 316/2018 y unificó las dos obligaciones para quien comercializa bienes o servicios a distancia. Mientras Goblin Master sea gratuito no aplican; el botón de baja de la cuenta ya existe (Zona de peligro del perfil) | [Beccar Varela](https://beccarvarela.com/en/novedades/disposicion-n-954-2025-actualizacion-integral-de-la-normativa-sobre-contratacion-a-distancia-derecho-de-arrepentimiento-y-baja-de-servicios/), [Allende & Brea](https://allende.com/administrativo/el-gobierno-refuerza-la-proteccion-al-consumidor-en-el-comercio-electronico-09-05-2025/), [Tanoira Cassagne](https://www.tanoiracassagne.com/en/defensa-del-consumidor-nueva-disposicion-refuerza-el-derecho-de-arrepentimiento-y-baja-de-servicios-en-contrataciones-a-distancia-2/) |

## 4. Cookies

Solo hay cookies propias y necesarias, verificado en el código:

| Cookie | Atributos | Duración |
|---|---|---|
| `gm_session` | `HttpOnly`, `SameSite=Lax`, `Secure` en producción | `JWT_EXPIRATION_MS` (1 h por defecto) |
| `gm_auth` | `SameSite=Lax`, `Secure` en producción | La misma que `gm_session` |
| `XSRF-TOKEN` | De Spring; legible por el front | De sesión del navegador |
| `NEXT_LOCALE` | `SameSite=Lax`; desde esta fase, `Secure` cuando el sitio va por HTTPS | 1 año |

No se usa `localStorage`. **Decisión: no hay banner de cookies.** El criterio de referencia es el europeo (Directiva 2002/58/CE, art. 5.3): lo estrictamente necesario no requiere consentimiento, y la ley argentina no regula las cookies en particular. Si se agrega analítica o publicidad, hay que sumar un aviso con consentimiento.

**Pendiente para la Fase 8:** `XSRF-TOKEN` lleva `Secure` solo si Spring ve la petición como HTTPS. Detrás de un proxy hace falta `server.forward-headers-strategy`.

## 5. Paizo

Fuente principal: **Community Use Policy**, versión del 22 de agosto de 2024, leída del [PDF oficial](https://downloads.paizo.com/CommunityUsePolicy.pdf). `paizo.com` rechaza las lecturas automáticas.

| Punto de la política | Qué dice | Cómo lo cumple Goblin Master |
|---|---|---|
| 1. Gratuito | Acceso gratis y sin trabas: no exigir encuestas, listas de email ni muros de pago. **Permite** donaciones (Patreon), publicidad web y patrocinios identificados | El compendio se consulta sin cuenta. La cuenta solo hace falta para las campañas, que son una función propia |
| 2. No oficial | No sugerir que Paizo avala el proyecto; reproducir los avisos de copyright y marca del material usado | Aviso textual en el pie de todas las páginas y en `propiedad-intelectual.md`. Test LG-02 |
| 3. Otros titulares | Respetar las licencias de terceros | OGL, GPLv3, OFL y MIT documentadas (sección 7) |
| 4. No dañar a Paizo | Nada de contenido para adultos ni inapropiado para menores; no imitar su *trade dress* | Prohibido en las normas de la comunidad. El diseño es propio |
| 5. Cumplir la ley | — | — |
| 6. No comercial | Si Paizo cree que operás como un negocio con su material, se revocan los permisos | Bloqueante L6 si se cobra |
| Aviso | Texto en inglés que hay que incluir en el proyecto | Textual, en el pie con `lang="en"` y en el documento con traducción |
| Contacto | Publicar un contacto actualizado en un lugar visible | Enlace "Contacto" en el pie (falta el email, L1) |
| Permisos | Referenciar de forma descriptiva marcas y nombres propios (personajes, deidades, lugares) | Cubre los nombres de ambientación que aparecen en el compendio |

Otras fuentes consultadas: [licencias de Paizo](https://paizo.com/licenses/), [FAQ de la Compatibility License](https://paizo.com/licenses/compatibility/faq) y [cambios de 2024](https://paizo.com/blog/updates-on-the-community-use-policy-and-fan-content-policy). En julio de 2024 Paizo reemplazó la CUP por una Fan Content Policy y en agosto la restituyó. La Pathfinder Compatibility License solo autoriza usar un logo de compatibilidad y no cubre textos de ambientación.

## 6. Open Game License y libros fuente

El texto de las reglas es Open Game Content bajo la **OGL 1.0a**. Su texto completo se copió sin cambios del `OGL.txt` del sistema de Foundry y está en `propiedad-intelectual.md`. Hay dos problemas:

1. **La sección 15 está incompleta.** La que trae Foundry solo nombra la OGL, el SRD de Wizards of the Coast y Foundry. La OGL (sección 6) exige agregar el aviso de copyright de **cada** obra de la que se copia contenido abierto.
2. **Product Identity.** El contenido viene de 124 libros, muchos de ambientación. Paizo declara como Product Identity los nombres propios, lugares y deidades de esos libros. Para un proyecto no comercial, la CUP permite referenciarlos de forma descriptiva; con un modelo pago habría que revisarlos.

Libros fuente del contenido importado, con la cantidad de entradas de cada uno (conjuros, dotes y reglas, según el campo `source`):

| Libro | Entradas |
|---|:-:|
| Core Rulebook | 799 |
| Advanced Player's Guide | 291 |
| Ultimate Magic | 235 |
| Ultimate Combat | 152 |
| Advanced Class Guide | 51 |
| Inner Sea Gods | 32 |
| Advanced Race Guide | 31 |
| Pathfinder Unchained | 24 |
| Ultimate Intrigue | 24 |
| Adventurer's Guide | 14 |
| Pathfinder Chronicles: Gods and Magic | 14 |
| Bestiary [1] | 12 |
| Arcane Anthology | 11 |
| Horror Adventures | 9 |
| Legacy of Dragons | 9 |
| Black Markets | 8 |
| Inner Sea Magic | 8 |
| Inner Sea Temples | 8 |
| Occult Adventures | 8 |
| Planar Adventures | 8 |
| Ultimate Wilderness | 8 |
| Dwarves of Golarion | 7 |
| Faiths of Purity | 7 |
| Knights of the Inner Sea | 7 |
| The Inner Sea World Guide | 7 |
| Champions of Purity | 6 |
| Heroes of the Streets | 6 |
| Villain Codex | 6 |
| Disciple's Doctrine | 5 |
| Faiths of Balance | 5 |
| Taldor, Echoes of Glory | 5 |
| Technology Guide | 5 |
| Armor Master's Handbook | 4 |
| Blood of Shadows | 4 |
| Book of the Damned | 4 |
| Demon Hunter's Handbook | 4 |
| Elemental Master's Handbook | 4 |
| Healer's Handbook | 4 |
| Heroes of the High Court | 4 |
| Inner Sea Intrigue | 4 |
| Melee Tactics Toolbox | 4 |
| Monster Codex | 4 |
| Pathfinder Chronicles: Dark Markets: A Guide to Katapesh | 4 |
| Plane-Hopper's Handbook | 4 |
| Adventurer's Armory 2 | 3 |
| Agents of Evil | 3 |
| Andoran, Spirit of Liberty | 3 |
| Animal Archive | 3 |
| Aquatic Adventures | 3 |
| Blood of the Ancients | 3 |
| Blood of the Beast | 3 |
| Dirty Tactics Toolbox | 3 |
| Divine Anthology | 3 |
| Magic Tactics Toolbox | 3 |
| Orcs of Golarion | 3 |
| Pathfinder Chronicles: Faction Guide | 3 |
| The First World, Realm of the Fey | 3 |
| Undead Slayer's Handbook | 3 |
| Blood of the Sea | 2 |
| Curse of the Crimson Throne #2: Seven Days to the Grave | 2 |
| Faiths of Corruption | 2 |
| Giantslayer #1: Battle of Bloodmarch Hill | 2 |
| Heroes of the Darklands | 2 |
| Kobolds of Golarion | 2 |
| Legacy of Fire #6: The Final Wish | 2 |
| Lords of Chaos | 2 |
| Mummy's Mask #4: Secrets of the Sphinx | 2 |
| Mythic Adventures | 2 |
| PZO9000-18E | 2 |
| Pathfinder Society Field Guide | 2 |
| Pathfinder Society Primer | 2 |
| People of the Wastes | 2 |
| Rise of the Runelords #2: The Skinsaw Murders | 2 |
| Rival Guide | 2 |
| Shattered Star #2: Curse of the Lady's Light | 2 |
| Spymaster's Handbook | 2 |
| Cheliax, Empire of Devils | 1 |
| Chronicle of Legends | 1 |
| Chronicle of the Righteous | 1 |
| Council of Thieves #2: The Sixfold Trial | 1 |
| Council of Thieves #5: Mother of Flies | 1 |
| Curse of the Crimson Throne | 1 |
| Faiths & Philosophies | 1 |
| Haunted Heroes Handbook | 1 |
| Heroes from the Fringe | 1 |
| Heroes of the Wild | 1 |
| Humans of Golarion | 1 |
| Inner Sea Races | 1 |
| Ironfang Invasion #1: Trail of the Hunted | 1 |
| Jade Regent #2: Night of Frozen Shadows | 1 |
| Kingmaker #2: Rivers Run Red | 1 |
| Kingmaker #5: War of the River Kings | 1 |
| Legacy of Fire #5: The Impossible Eye | 1 |
| Legacy of the First World | 1 |
| Monster Hunter's Handbook | 1 |
| Occult Mysteries | 1 |
| Osirion, Land of Pharaohs | 1 |
| Path of the Hellknight | 1 |
| Pathfinder Chronicles: Dungeon Denizens Revisited | 1 |
| Pathfinder Chronicles: Guide to the River Kingdoms | 1 |
| Pathfinder Chronicles: Seekers of Secrets | 1 |
| Paths of the Righteous | 1 |
| People of the North | 1 |
| People of the River | 1 |
| People of the Sands | 1 |
| People of the Stars | 1 |
| Potions & Poisons | 1 |
| Qadira, Jewel of the East | 1 |
| Quests & Campaigns | 1 |
| Reign of Winter #1: The Snows of Summer | 1 |
| Reign of Winter #2: The Shackled Hut | 1 |
| Return of the Runelords #2: It Came from Hollow Mountain | 1 |
| Rise of the Runelords #5: Sins of the Saviors | 1 |
| Rise of the Runelords Anniversary Edition | 1 |
| Sargava, the Lost Colony | 1 |
| Second Darkness #2: Children of the Void | 1 |
| Second Darkness #5: A Memory of Darkness | 1 |
| Second Darkness Player's Guide | 1 |
| Serpent's Skull #2: Racing to Ruin | 1 |
| Skull & Shackles #1: The Wormwood Mutiny | 1 |
| Tyrant's Grasp #2: Eulogy for Roslar's Coffer | 1 |
| Tyrant's Grasp #5: Borne by the Sun's Grace | 1 |
| Wilderness Origins | 1 |
| Wrath of the Righteous #5: Herald of the Ivory Labyrinth | 1 |

`PZO9000-18E` es un código de producto que trae la fuente sin el nombre del libro. Hay que identificarlo.

## 7. Licencias de terceros

| Componente | Licencia | Observación |
|---|---|---|
| Datos de Foundry PF1 (inglés) | GPLv3 (código); texto de reglas bajo OGL | `official-content.json.gz` deriva de esos datos |
| pf1e-es (español) | GPLv3 según el repositorio usado al importar | Confirmar en su repositorio |
| Alegreya y Alegreya Sans | SIL OFL 1.1 | `next/font` las sirve desde el propio servidor, sin pedidos a Google |
| Íconos (`Icon.tsx`) | MIT (Feather, Cole Bemis) | Los trazos coinciden con los de Feather (por ejemplo `users` y `search`). Falta copiar la línea de copyright exacta del LICENSE de Feather |
| npm (130 paquetes de producción, según `package-lock.json`) | 80 MIT, 20 Apache-2.0, 11 Apache+MIT, 2 BSD-3, ISC, 0BSD | LGPL-3.0: 10 paquetes opcionales `@img/sharp-libvips-*` (optimizador de imágenes de Next, que no se usa). CC-BY-4.0: `caniuse-lite` (datos usados al compilar) |
| Maven (86 dependencias de runtime, según los POM del repositorio local) | Mayoría Apache-2.0; también MIT, BSD, EPL/EDL | `hibernate-core`: LGPL 2.1. `mysql-connector-j`: GPLv2 con Universal FOSS Exception |

**Cómo se midió:**
- **npm:** se leyó el campo `license` de `package-lock.json` (paquetes sin `dev`). `license-checker` no se pudo correr: el entorno no permitió descargar y ejecutar un paquete externo.
- **Maven:** `./mvnw dependency:list -DincludeScope=runtime` y luego la lectura de `<licenses>` de cada POM, siguiendo el POM padre cuando hacía falta.

**Ni el backend ni el front tienen archivo `LICENSE`.** Antes de publicar el repositorio hay que elegir una licencia para el código propio, compatible con el archivo de datos derivado de GPLv3 (ver "Datos y traducciones de la comunidad" en `propiedad-intelectual.md`).

## 8. Reportes de contenido

**Decisión: no se implementa `POST /api/reports`.** El contenido casero y las campañas solo los ven su autor y los participantes que invita, y no hay contenido público entre desconocidos. Alcanza con un email de denuncias, con plazo y procedimiento descritos en `normas-comunidad.md`. Si se agregan funciones públicas (compartir homebrew, perfiles públicos), conviene sumar el endpoint y una cola de moderación.

## 9. Cambios en la app

| Cambio | Detalle |
|---|---|
| **Aceptación en el registro** | Casilla obligatoria "Leí y acepto los Términos y condiciones y la Política de privacidad", con enlaces que se abren en otra pestaña. El backend exige `acceptTerms: true` (`@AssertTrue`; si falta vale `false` y da 400 con `fieldErrors.acceptTerms`) |
| **Constancia** | V52 agrega `users.terms_accepted_at` y `users.terms_version`. La versión sale de `app.legal.terms-version` (`LEGAL_TERMS_VERSION`, hoy `2026-12-05`), que tiene que coincidir con la de los documentos: lo controla un test (LG-02). Las cuentas previas y las que crea un ADMIN quedan en `NULL` |
| **Rutas `/legal` y `/legal/[doc]`** | Leen el markdown en el servidor y lo convierten en elementos de React (`src/lib/legalMarkdown.tsx`), sin `dangerouslySetInnerHTML` ni dependencias nuevas. Índice de secciones, datos pendientes resaltados y notas para el abogado. Un documento inexistente da 404 desde el middleware |
| **Pie** | Enlaces a los cinco documentos principales y a "Contacto", y el aviso textual de la Community Use Policy |
| **`ATTRIBUTION.md` e importador** | El aviso de la CUP se actualizó a la versión de 2024. El importador lo genera igual, para que una nueva importación no lo pise |
| **Cookie de idioma** | `NEXT_LOCALE` lleva `Secure` cuando el sitio va por HTTPS |

## 10. Pendientes

| Prioridad | Pendiente |
|---|---|
| Bloqueante | L1 a L5 (y L6 si se cobra) |
| Importante | Pedir de nuevo la aceptación cuando cambie la versión de los documentos (hoy solo se guarda en el registro) |
| Importante | Exportación de datos del usuario (`GET /api/users/me/export`) para facilitar el derecho de acceso sin pasar por el email |
| Recomendado | Borrar las campañas que quedan archivadas sin participantes al dar de baja una cuenta (nombre, descripción y portada en Cloudinary) |
| Recomendado | Traducir los documentos al inglés después de la revisión legal |
| Recomendado | Generar un archivo de avisos de terceros (`THIRD-PARTY-NOTICES`) al compilar la imagen de Docker (Fase 8) |

## 11. Publicidad, créditos por libro y otros sistemas (2026-12-10)

Ampliación de las secciones 5 y 6 ante la decisión de monetizar con anuncios. **No es asesoramiento legal.** Fuentes leídas: el PDF de la [Community Use Policy](https://downloads.paizo.com/CommunityUsePolicy.pdf) (22/08/2024), el PDF de la [licencia ORC](https://downloads.paizo.com/ORC_LicenseFINAL.pdf), la [página de licencias de Archives of Nethys](https://2e.aonprd.com/Licenses.aspx) y la [página del SRD en D&D Beyond](https://www.dndbeyond.com/srd).

### 11.1 Anuncios con contenido de Pathfinder

Hay dos permisos distintos en juego, y los anuncios afectan solo a uno:

| Permiso | Qué cubre | ¿Admite anuncios? |
|---|---|---|
| OGL 1.0a | El texto de reglas (conjuros, dotes, reglas) | Sí. La OGL no distingue uso comercial |
| Community Use Policy | Lo que no es contenido abierto: la marca "Pathfinder" y los nombres de ambientación (deidades, lugares, personajes) | Sí, con condiciones |

La CUP dice textualmente que el proyecto tiene que ser gratis y sin trabas (punto 1.a), pero permite "generate advertising revenue via YouTube, Twitch, and web ads" (1.b) y patrocinios pagos identificados (1.c).

**Riesgos y condiciones con anuncios:**

- **"Operar como negocio" (punto 6).** Si Paizo considera que operás como un negocio con su material, se revocan los permisos. El texto no pone un tope a lo que se gana. Un empleado de Paizo respondió en el foro que el ingreso por anuncios o donaciones debería cubrir el costo de mantener el proyecto, y que ganar más convierte al proyecto en comercial ([hilo](https://paizo.com/threads/rzs2utwd)). Es una respuesta del foro, no el texto de la política, pero muestra el criterio de Paizo.
- **Sin muros.** No se puede exigir registro, email ni encuestas para ver el contenido de Paizo. El compendio ya es público; las campañas (que piden cuenta) son una función propia y no reproducen material de Paizo. **No hay que poner contenido de Paizo detrás de un plan pago ni de "ver un anuncio para desbloquear".**
- **Anuncios no aptos para menores.** La política prohíbe usar el material para contenido adulto u ofensivo (punto 4). Hay que bloquear esas categorías en la red de anuncios.
- **No parecer oficial.** Ningún anuncio ni patrocinio puede sugerir que Paizo avala el sitio.
- **Paizo puede retirar el permiso** en cualquier momento y sin motivo, y el titular del sitio indemniza a Paizo si hay un reclamo por el proyecto.

**Lo que hay que mostrar** (ya está en el pie y en `propiedad-intelectual.md`):

1. El aviso de la CUP, textual, en inglés.
2. Los avisos de copyright y marca de Paizo del material usado (punto 2), y los créditos de autores cuando el material los tenga. En la práctica se cumple con la sección 15 de la OGL completa (11.2).
3. Un contacto visible y actualizado (bloqueante L1).

**Lo que suman los anuncios fuera de Paizo:**

- Cambian la decisión de la sección 4: las cookies de publicidad necesitan aviso y consentimiento, y hay que actualizar `cookies.md` y `privacidad.md` (red de anuncios como tercero, transferencias internacionales).
- Google AdSense exige una plataforma de consentimiento certificada para visitantes de la UE, Reino Unido y Suiza.
- La CSP (`src/lib/csp.ts`) tiene que habilitar los dominios de la red de anuncios.

### 11.2 ¿Hay que nombrar cada libro?

**Sí.** La sección 6 de la OGL 1.0a obliga a copiar el texto exacto del aviso de copyright (la sección 15) de cada obra de la que se copia contenido abierto. Para Pathfinder 1e eso significa:

- Una entrada por cada uno de los 124 libros de la sección 6. Formato habitual: título, año, titular y autores; por ejemplo, el del *Core Rulebook* (2009, Paizo Publishing, LLC; autor principal Jason Bulmahn).
- **Además, las entradas que cada libro arrastra en su propia sección 15**: el SRD de Wizards of the Coast, *Tome of Horrors* (Necromancer Games), material de Green Ronin y otros. Archives of Nethys lista unas 200 entradas por eso.
- La sección 15 de Foundry y del módulo `pf1e-es` (traductor incluido).

Fuente práctica: las secciones 15 completas están en el final de cada libro y en sitios que ya las recopilaron (Archives of Nethys para 1e, d20pfsrd). El importador ya conoce el libro de cada entrada (`source`), así que la lista se puede generar automáticamente y ajustarse si cambia el contenido importado. Queda pendiente identificar `PZO9000-18E`.

### 11.3 Pathfinder 2.ª edición

| Contenido | Licencia | Qué exige |
|---|---|---|
| Libros previos al Remaster (2019–2023: Core Rulebook, Advanced Player's Guide…) | OGL 1.0a | Lo mismo que 1e: OGL completa y sección 15 por libro |
| Remaster (desde noviembre de 2023: Player Core, GM Core, Monster Core…) | **ORC** | Ver abajo |
| Nombres de Golarion, marca "Pathfinder" | CUP (o licencia comercial) | Igual que en 1e |

**La licencia ORC** es abierta, perpetua e irrevocable y **admite uso comercial** (los anuncios no son problema para el texto de reglas). Exige (sección III):

1. **Aviso ORC:** el texto de la licencia que indica dónde está registrada (Biblioteca del Congreso de EE. UU., TX 9-307-067) y que no hay garantías.
2. **Atribución:** cada licenciante o creador del material usado, **incluidos los de arriba en la cadena**. Es decir, también una entrada por libro, con el formato título, aviso de copyright y autores.
3. **Material reservado:** declarar el material reservado propio, si lo hay.
4. **Material liberado:** declarar lo propio que se ofrece como ORC, si lo hay.

**Lo que la ORC no cubre** es el "Reserved Material": nombres propios, personajes, deidades, lugares, organizaciones, historias, arte y marcas. Para eso sigue haciendo falta la CUP, con las mismas condiciones de 11.1.

**Atención:** el contenido adaptado (por ejemplo, la traducción al español del texto ORC) queda también bajo la ORC. Hay que ofrecerlo con la misma licencia, sin condiciones extra.

### 11.4 D&D 5.ª edición

| SRD | Reglas | Licencia |
|---|---|---|
| SRD 5.1 | 2014 | OGL 1.0a **o** CC-BY-4.0, a elección |
| SRD 5.2 / 5.2.1 | 2024 | CC-BY-4.0 |

**CC-BY-4.0 admite uso comercial sin condiciones**, más allá de la atribución. Los anuncios y hasta el cobro están permitidos para el texto del SRD.

**Requisitos de CC-BY-4.0:**

- **Atribución:** la frase exacta del preámbulo de cada SRD. Nombra el SRD, a Wizards of the Coast LLC y el enlace al SRD, y agrega el enlace a la licencia CC-BY-4.0. Hay que copiarla del PDF de la versión usada: la de 5.1 y la de 5.2.1 no son iguales.
- **Cambios:** con CC-BY hay que indicar si el material se modificó; una traducción es una modificación.
- **Créditos:** Wizards pide no darle otros créditos además de esa frase.

**Lo que NO se puede usar:** solo el SRD es abierto.

- Quedan afuera los demás libros (*Xanathar's*, *Tasha's*, etc.), los ambientes (Forgotten Realms y otros) y los monstruos y personajes que no están en el SRD (por ejemplo el Beholder, Strahd, Tiamat), además de las clases y especies fuera del SRD (Artificer, Aasimar).
- Tampoco se puede usar la marca "Dungeons & Dragons" ni el logo. Sí se puede decir "compatible con la quinta edición" o "compatible con 5E".
- La Fan Content Policy de Wizards no autoriza reproducir el contenido de los libros.

### 11.5 Resumen para decidir

| Sistema | Texto de reglas | ¿Anuncios? | Créditos |
|---|---|---|---|
| Pathfinder 1e | OGL | Sí | OGL + sección 15 por libro (~200 entradas) + aviso CUP |
| Pathfinder 2e (previo al Remaster) | OGL | Sí | Igual que 1e, con los libros de 2e |
| Pathfinder 2e (Remaster) | ORC | Sí | Aviso ORC + atribución por libro + aviso CUP |
| D&D 5e | CC-BY-4.0 (SRD) | Sí, sin límite | La frase del SRD |

Para Pathfinder (las dos ediciones), los anuncios dependen de que Paizo no considere el sitio un negocio. Si los ingresos crecen mucho, o si se cobra algo, hay que pasar a una licencia comercial de Paizo (Pathfinder Infinite o un acuerdo directo).
