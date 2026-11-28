// Worker de BookAF: recibe pedrogomez.dev/proyecto/bookaf* y lo pasa al contenedor con la
// app Spring Boot. Una sola instancia con nombre fijo, porque el libro, el ledger y el caos
// de la demo son compartidos por todos los visitantes.
import { Container, getContainer } from "@cloudflare/containers";

export class BookafContainer extends Container {
  defaultPort = 8080;
  // La JVM tarda en arrancar: el contenedor sigue despierto un rato tras la última visita.
  // Al dormirse se pierde el estado en memoria y la demo vuelve a sembrarse al arrancar.
  sleepAfter = "20m";
  // Perfil memory: no necesita salir a internet.
  enableInternet = false;

  constructor(ctx, env) {
    super(ctx, env);
    this.envVars = {
      SPRING_PROFILES_ACTIVE: "memory",
      SERVER_SERVLET_CONTEXT_PATH: "/proyecto/bookaf",
      // El Host que ve el contenedor no es pedrogomez.dev, así que el «mismo origen» no basta para /ws/market.
      BOOKAF_WS_ALLOWED_ORIGINS: "https://pedrogomez.dev,https://www.pedrogomez.dev,https://bookaf.pedrojgomezperez.workers.dev",
      JAVA_TOOL_OPTIONS: "-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -XX:TieredStopAtLevel=1",
    };
  }

  onStart() {
    console.log("bookaf: contenedor arrancado");
  }

  onStop(params) {
    console.log("bookaf: contenedor parado", JSON.stringify(params));
  }

  onError(error) {
    console.error("bookaf: error del contenedor", error?.message ?? String(error));
    throw error;
  }
}

const PREFIX = "/proyecto/bookaf";

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    // workers.dev o cualquier ruta fuera del prefijo: se redirige a la app.
    if (!url.pathname.startsWith(PREFIX)) {
      return Response.redirect(`${url.origin}${PREFIX}/`, 302);
    }
    // Sin barra final, las rutas relativas del front (css/, js/, api/) se resolverían mal.
    if (url.pathname === PREFIX) {
      return Response.redirect(`${url.origin}${PREFIX}/${url.search}`, 301);
    }
    return getContainer(env.BOOKAF, "bookaf").fetch(request);
  },
};
