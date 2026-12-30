# Relevamiento de canales argentinos con vivo oficial (15/12/2026)

Referencias de la columna "Fuente":
- **HLS**: `.m3u8` propio que respondió con curl. Se reproduce directo con ExoPlayer.
- **HLS?**: el `.m3u8` está en la página pero no respondió (404, timeout o TLS).
- **YT**: YouTube Live; usar `/@handle/live` o `/channel/<ID>/live`, no `watch?v=`.
- **Embed**: reproductor de terceros (Magma/edge-apps, vodgc, Dailymotion, Kick, Twitch). El stream directo está protegido.

Solo señales oficiales y gratuitas.

## Cuyo

| Provincia | Canal | Tipo | Fuente |
|---|---|---|---|
| Mendoza | Canal 9 Televida (El Nueve) | privado | HLS `https://unlimited1-saopaulo.dps.live/televidaar/televidaar.smil/playlist.m3u8` (resolver desde `https://rudo.video/live/televidaar`, `streamURL = '...'`) |
| Mendoza | El Siete (Canal 7) | privado | YT `https://www.youtube.com/channel/UC64ZNqX0FQHabP8iIkmnR3A/live` |
| Mendoza | Señal U (UNCuyo) | universitario | HLS? `https://live20.bozztv.com/giatv/giatv-canal30tda/canal30tda/chunks.m3u8` (error TLS desde la PC); YT `@SenalUtv` esporádico |
| San Juan | Telesol (Canal 5) | privado | YT `https://www.youtube.com/@telesol5sj/live`; HLS? `https://cdn1.tvlin.net/open/telesol/playlist.m3u8` (certificado no valida) |
| San Juan | Canal 8 San Juan | privado | YT `https://www.youtube.com/channel/UC5UKMEIoqvNDMSDz2_6Sn9g/live` |
| San Juan | Canal 13 San Juan | privado | YT `https://www.youtube.com/@CANAL13SANJUANTV/live` |
| San Juan | Canal 4 San Juan | cable | YT `https://www.youtube.com/@canal4sanjuan774/live` (sin vivo al revisar) |
| San Juan | Xama TV (UNSJ) | universitario | reproductor propio en https://xama.unsj.edu.ar/, fuente no identificada |
| San Luis | San Luis + | provincial | HLS `https://stream.condoristream.com/live/gFNNZzfsW2e8VsnfRnqP2oHtOMK9V8GO/index.m3u8` (vía API Condori Stream `bb4044cb-6501-4572-b55e-71c534d50b38`) |
| La Rioja | Canal 9 RTR | provincial | HLS `https://streaming7.locucionar.com:19360/canal9larioja/canal9larioja.m3u8` |

Descartado: Acequia (Mendoza), cerrado desde 2024.

## NOA

| Provincia | Canal | Tipo | Fuente |
|---|---|---|---|
| Tucumán | El Ocho (Canal 8) | privado | YT `https://www.youtube.com/@elochotuc/live`; Embed edge-apps `elochotv-100168` (HLS da 403) |
| Tucumán | Canal 10 (UNT) | universitario | YT `https://www.youtube.com/@canal10tuc/live` |
| Salta | El Once TV (Canal 11) | privado | YT `https://www.youtube.com/@ElOnceTvSalta/live`; Embed Kick `eloncetv` |
| Salta | Multivisión Federal | cable | HLS `https://videostream.shockmedia.com.ar/hls/multivisionfederal/multivisionfederal.m3u8` |
| Jujuy | Canal 7 Jujuy | privado | YT `https://www.youtube.com/@canal7jujuy/live` (sin vivo al revisar) |
| Jujuy | Canal 4 Jujuy | cable | YT `https://www.youtube.com/@Canal4JujuyArg/live` |
| Catamarca | CRTV (Catamarca Radio y Televisión) | provincial | YT `https://www.youtube.com/@catamarcaradioytelevision/live` |
| Santiago del Estero | Canal 7 | privado | HLS `https://stream.arcast.com.ar/envivo/castv/playlist.m3u8` (atribución por Diario Panorama, a confirmar); YT `https://www.youtube.com/@canal7santiago/live` |

Dudoso: `@canal9salta` (operador desconocido).

## NEA

| Provincia | Canal | Tipo | Fuente |
|---|---|---|---|
| Misiones | Canal 12 Misiones | provincial | Embed edge-apps `c12_live01-100129` (HLS da 403); YT `@canal12misiones` |
| Misiones | Canal 2 Misiones | privado | HLS `https://nd106.republicaservers.com:4433/hls/canal2misioness/index.m3u8` |
| Misiones | Misiones Cuatro | cable | HLS `https://iptv.ixfo.com.ar:30443/live-HD/MISIONES4/playlist.m3u8` |
| Corrientes | 13 Max (Canal 13) | privado | HLS? leer de https://www.13maxtv.com/en-vivo/ en cada arranque (URL con año, dio 404) |
| Chaco | Ciudad Televisión | privado | HLS `https://617c5175c970b.streamlock.net:4444/chacodxdtv/livenew/playlist.m3u8` |
| Chaco | Canal 9 Resistencia | privado | YT `https://www.youtube.com/@canal9chaco/live` (sin vivo al revisar) |
| Chaco | UNCAus TV | universitario | YT `https://www.youtube.com/@uncaustv/live` (sin vivo al revisar) |
| Formosa | Lapacho Canal 11 | provincial | HLS `https://stmvideo6.livecastv.com/oncestream/oncestream/playlist.m3u8` |
| Formosa | Canal 3 Formosa | provincial | HLS `https://stmvideo3.livecastv.com/agenfor/agenfor/playlist.m3u8` |
| Entre Ríos | Canal 9 Litoral | privado | HLS `https://stream.arcast.live/canal9litoralhd/ngrp:canal9litoralhd_all/playlist.m3u8`; YT `@NueveLitoral1` |
| Entre Ríos | Elonce | privado | YT `https://www.youtube.com/@eloncecom/live` |
| Entre Ríos | Canal 6 Entre Ríos TV | privado | YT `https://www.youtube.com/@canal6ertv/live` |

Sin vivo oficial encontrado: Chaco TV y Corrientes TV (sus dominios redirigen a un agregador ajeno).

## Centro

| Provincia | Canal | Tipo | Fuente |
|---|---|---|---|
| Córdoba | El Doce (Canal 12) | privado | YT `https://www.youtube.com/@eldoce/live`; Embed vodgc (403) |
| Córdoba | Canal 10 (SRT, UNC) | universitario | YT `https://www.youtube.com/@canal10cordoba/live` (24 h); HLS? arcast `canal10` (404) |
| Córdoba | Telefe Córdoba (Canal 8) | privado | YT `https://www.youtube.com/@telefecordoba/live`; Embed Dailymotion restringido |
| Córdoba | Canal C | cable | YT `https://www.youtube.com/user/CanalCCordoba/live`; Embed Kick `canalc` |
| Córdoba | Uniteve (UNVM) | universitario | YT `@uniteve` (sin vivo permanente) |
| Santa Fe | El Tres (Canal 3 Rosario) | privado | YT `https://www.youtube.com/channel/UCW1sJwBOGgPhSPXJ-6pjF6w/live` |
| Santa Fe | Telefe Rosario (Canal 5) | privado | Embed Dailymotion restringido a dominios de Telefe |
| Santa Fe | Telefe Santa Fe (Canal 13) | privado | Embed Dailymotion restringido a dominios de Telefe |
| Santa Fe | RTS Medios | provincial | YT `https://www.youtube.com/@RTSMedios/live` |
| Santa Fe | Litus TV (UNL) | universitario | HLS `https://edge.enhdtv.com/litustv/index.m3u8` |
| Santa Fe | Aire de Santa Fe | cable | HLS `https://mdstrm.com/live-stream-playlist/6931a0eb06778645348008e0.m3u8` |
| La Pampa | TV Pública Pampeana (Canal 3) | provincial | HLS `https://stream.arcast.com.ar/c3lapampa/ngrp:c3lapampa_all/playlist.m3u8` |
| La Pampa | CPE | cable | YT, sin vivo |

## Buenos Aires

| Jurisdicción | Canal | Tipo | Fuente |
|---|---|---|---|
| CABA | Telefe | privado | YT `https://www.youtube.com/@telefe/live` |
| CABA | Telefe Noticias | privado | YT `https://www.youtube.com/@Telefenoticias/live` (24 h) |
| CABA | El Trece | privado | YT `https://www.youtube.com/@eltrece/live` |
| CABA | El Nueve (Canal 9) | privado | YT `https://www.youtube.com/@elnueve/live` |
| CABA | América TV | privado | YT `https://www.youtube.com/@americaenvivo/live` (sin vivo al revisar); Embed edge-apps |
| CABA | Canal 7 (TV Pública) | público | YT `https://www.youtube.com/@CanalSieteOk/live` |
| CABA | TN | privado | YT `https://www.youtube.com/@todonoticias/live` |
| CABA | C5N | privado | YT `https://www.youtube.com/@c5n/live` |
| CABA | A24 | privado | YT `https://www.youtube.com/@a24com/live` |
| CABA | LN+ | privado | YT `https://www.youtube.com/@lanacion/live` |
| CABA | Crónica TV | privado | YT `https://www.youtube.com/@cronicatv/live` |
| CABA | Canal 26 | privado | YT `https://www.youtube.com/@canal26/live` |
| CABA | Canal de la Ciudad | público | YT `https://www.youtube.com/@CanalCiudadBA/live` |
| CABA | DeporTV | público | Embed Castr, aparentemente apagado |
| CABA | Encuentro / Pakapaka | público | YT `@encuentro` / `@canalpakapaka`, sin vivo al revisar |
| PBA | Canal 10 Mar del Plata | privado | Embed edge-apps `canal10mdq-100044` |
| PBA | TV UNLP (La Plata) | universitario | HLS? `https://stratus.stream.cespi.unlp.edu.ar/hls/tvunlp.m3u8` (timeout) |
| PBA | Canal 8 Mar del Plata | privado | YT `@canal8mardelplata` (sin vivo al revisar) |

Sin confirmar: Net TV, IP Noticias, Bravo; en PBA, Canal 7 y Telefe Bahía Blanca, Eco TV Tandil, Celta TV, Canal 10 Junín, Canal 4 Pergamino.

## Patagonia

| Provincia | Canal | Tipo | Fuente |
|---|---|---|---|
| Neuquén | Canal 7 Neuquén | privado | HLS `https://stream.arcast.com.ar/c7nq/ngrp:c7nq_all/playlist.m3u8` (probar sin Referer); YT `@canal7neuquen` |
| Neuquén | RTN | provincial | HLS `https://media.neuquen.gov.ar/rtn/television/playlist.m3u8` |
| Río Negro | Canal 10 Río Negro | provincial | YT `https://www.youtube.com/@Canal10RN/live` |
| Río Negro | El Seis TV (Bariloche) | privado | YT `https://www.youtube.com/@elseisTV/live` |
| Chubut | Canal 7 Chubut | provincial | YT `https://www.youtube.com/@C7Chubut/live` (sin vivo al revisar) |
| Chubut | AZM TV Canal 9 (Comodoro) | privado | Embed Twitch `azmtvPatagonia`; YT `@canal9comodoro` |
| Santa Cruz | Canal 9 Santa Cruz | provincial | HLS `https://vivo.cdnvid.com/canal9.m3u8` (24 h) |
| Tierra del Fuego | TV Pública Fueguina (Canal 11) | provincial | HLS `https://nd106.republicaservers.com:4433/hls/c8094/index.m3u8` (1080p) |
| Tierra del Fuego | Canal 13 Río Grande | provincial | YT `https://www.youtube.com/@Canal13RioGrande/live` (sin vivo al revisar) |
