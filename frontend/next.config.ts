import type { NextConfig } from "next";

// Origen real de la API a la que el navegador necesita conectarse (fetch/XHR):
// en dev es http://localhost:8080, en producción lo que se configure en
// NEXT_PUBLIC_API_URL. Sin esto en connect-src, el CSP bloquearía toda
// llamada al backend.
const apiOrigin = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080";

// CSP razonablemente estricta, no perfecta: 'unsafe-inline' en script-src es
// una concesión deliberada por el único script inline del sitio (la
// detección de tema oscuro/claro en layout.tsx, que debe ejecutar antes de
// la primera pintura para no parpadear — moverlo a un script con nonce
// requeriría middleware nuevo, fuera de alcance de este pase). Sigue
// bloqueando: scripts de otros orígenes, iframes de terceros, envío de datos
// a destinos no declarados, y objetos/plugins embebidos.
// React/Turbopack en modo desarrollo usan eval() internamente para el hot
// reload y la reconstrucción de stack traces (nunca en producción, lo dice
// el propio mensaje de advertencia de React). Sin 'unsafe-eval' aquí, el
// servidor de desarrollo directamente no carga. En build de producción
// (NODE_ENV=production) esta concesión no se agrega.
const esDesarrollo = process.env.NODE_ENV !== "production";

const csp = [
  "default-src 'self'",
  `script-src 'self' 'unsafe-inline' https://challenges.cloudflare.com${esDesarrollo ? " 'unsafe-eval'" : ""}`,
  "style-src 'self' 'unsafe-inline' https://challenges.cloudflare.com",
  // https: (sin restringir a un host) porque la imagen de portada de un
  // artículo puede ser un enlace externo que el admin pega a mano, no un
  // asset propio del sitio: no hay una lista fija de dominios que permitir
  // de antemano. apiOrigin además, explícito: las imágenes SUBIDAS desde el
  // computador (ver ImagenArticuloService) las sirve el propio backend, y en
  // desarrollo ese origen es http://localhost:8080 -- no "https:", así que
  // sin este agregado la regla de arriba no lo cubriría y la imagen no
  // cargaría en el panel ni en el sitio público al probar en local. En
  // producción ya está cubierto por "https:" (apiOrigin es el mismo dominio).
  `img-src 'self' data: blob: https: ${apiOrigin} https://challenges.cloudflare.com`,
  "font-src 'self' data:",
  "media-src 'self'",
  `connect-src 'self' ${apiOrigin} https://challenges.cloudflare.com`,
  // frame-src / child-src: permite incrustar reproductores de video (YouTube) en blogs y panel + iframe de Cloudflare Turnstile
  "frame-src 'self' https://challenges.cloudflare.com blob: https://www.youtube.com https://www.youtube-nocookie.com https://youtube.com",
  "child-src 'self' https://challenges.cloudflare.com blob: https://www.youtube.com https://www.youtube-nocookie.com https://youtube.com",
  // worker-src: Turnstile de Cloudflare requiere workers con blob: para ejecutar su desafío criptográfico
  "worker-src 'self' blob:",
  "frame-ancestors 'none'",
  "base-uri 'self'",
  "form-action 'self'",
  "object-src 'none'",
].join("; ");

const securityHeaders = [
  { key: "Content-Security-Policy", value: csp },
  { key: "X-Content-Type-Options", value: "nosniff" },
  // Redundante con frame-ancestors del CSP (que ya cubren los navegadores
  // modernos), pero se deja para navegadores viejos que solo respetan esta
  // cabecera clásica.
  { key: "X-Frame-Options", value: "DENY" },
  { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
  // Negados en todo el sitio salvo en la firma electrónica (ver cabecerasFirma abajo).
  { key: "Permissions-Policy", value: "camera=(), microphone=(), geolocation=(), payment=()" },
  // Solo tiene efecto real bajo HTTPS (el navegador la ignora en HTTP, como
  // en desarrollo local); se deja puesta para cuando el sitio se despliegue
  // con TLS real.
  { key: "Strict-Transport-Security", value: "max-age=63072000; includeSubDomains" },
];

// La firma electrónica (/firmar/**) sí necesita cámara y ubicación. Con la política global
// (camera=(), geolocation=()) el navegador rechazaba ambas SIN mostrar el aviso de permiso.
// Se abren solo para esa ruta y solo para el propio origen. También se permite allí el modelo
// de verificación facial (WebAssembly desde jsDelivr y el modelo desde Google), que el CSP
// general bloqueaba.
const cspFirma = csp
  .replace("script-src 'self'", "script-src 'self' 'wasm-unsafe-eval' https://cdn.jsdelivr.net")
  .replace("connect-src 'self'", "connect-src 'self' https://cdn.jsdelivr.net https://storage.googleapis.com");

const cabecerasFirma = [
  { key: "Content-Security-Policy", value: cspFirma },
  { key: "Permissions-Policy", value: "camera=(self), microphone=(), geolocation=(self), payment=()" },
  // El token del enlace es la credencial: no debe viajar a otros sitios en el Referer.
  { key: "Referrer-Policy", value: "no-referrer" },
];

const nextConfig: NextConfig = {
  // Quita la cabecera "X-Powered-By: Next.js": no aporta nada al visitante y
  // sí le regala al atacante una pista gratis de qué framework/versión atacar.
  poweredByHeader: false,
  // Compresión gzip/brotli automática de payloads
  compress: true,
  reactStrictMode: true,
  // Para el Dockerfile de producción: en vez de copiar todo node_modules (cientos de MB,
  // incluidas devDependencies de build), Next.js traza automáticamente qué archivos usa
  // cada página y genera un .next/standalone con solo eso + un server.js mínimo propio
  // (reemplaza "next start"). Reduce drásticamente el tamaño de la imagen y la memoria
  // que carga Node al arrancar, sin cambiar nada del comportamiento en desarrollo
  // ("next dev" ignora esta opción por completo).
  output: "standalone",
  // Optimización de imágenes: formatos modernos (AVIF y WebP) para reducir hasta 50% de peso
  images: {
    formats: ["image/avif", "image/webp"],
    deviceSizes: [640, 750, 828, 1080, 1200, 1920],
    imageSizes: [16, 32, 48, 64, 96, 128, 256, 384],
    minimumCacheTTL: 2592000,
  },
  // Sacudida de árboles (treeshaking) de librerías de íconos y animaciones
  experimental: {
    optimizePackageImports: ["@phosphor-icons/react", "motion", "gsap", "sonner"],
  },
  async headers() {
    return [
      {
        source: "/:path*",
        headers: securityHeaders,
      },
      // Va DESPUÉS de la regla general: ante la misma cabecera gana la última que coincide.
      {
        source: "/firmar/:path*",
        headers: cabecerasFirma,
      },
      // Los assets estáticos de marca (videos de fondo, logo, fotos del equipo, logos de
      // confianza) nunca cambian de contenido bajo el mismo nombre de archivo -- si algún
      // día se reemplaza uno, se renombra el archivo (cache-busting real) en vez de pisar
      // el mismo nombre. Sin este Cache-Control explícito, Next.js sirve estos archivos de
      // /public sin ninguna cabecera de caché fuerte: cada visita repetida (o cada
      // navegación entre secciones de la misma sesión) los vuelve a pedir enteros al
      // servidor en vez de servirlos directo desde el caché del navegador. "immutable"
      // evita incluso la revalidación condicional (If-None-Match) de un año completo.
      {
        source: "/(videos|marca|equipo|confianza|fondos)/:path*",
        headers: [{ key: "Cache-Control", value: "public, max-age=31536000, immutable" }],
      },
    ];
  },
};

export default nextConfig;
