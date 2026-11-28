# ADR 0001 · El dominio no conoce JPA ni Spring

- **Estado:** aceptado
- **Fecha:** 2026-11-28

## Contexto
Un motor de casación tiene que ser determinista, rápido de probar y fácil de razonar. Si las entidades del dominio llevan anotaciones de JPA, el modelo acaba sometido a lo que pide el ORM: constructores vacíos, setters, colecciones *lazy* e identidad atada a la base de datos. Además, la suite del dominio necesitaría un contexto Spring para ejecutarse.

## Decisión
- `bookaf-domain` no tiene **ninguna dependencia de producción**. `bookaf-application` depende solo del dominio y define los puertos `in` y `out`.
- La persistencia vive en dos adaptadores intercambiables: `persistence-memory` (perfil `memory`, el de por defecto) y `persistence-jpa` (perfil `postgres`). En el adaptador JPA, las entidades JPA son **clases distintas** de las de dominio y se traducen con mappers explícitos.
- Las dos implementaciones pasan **la misma suite de contrato**, publicada en el test-jar de `bookaf-application`.
- ArchUnit hace cumplir estas reglas en cada build: cero imports de Spring, Jakarta, JPA o Jackson en el dominio; ningún adaptador en la aplicación; ninguna dependencia entre adaptadores.

## Consecuencias
- ➕ Los tests del dominio no necesitan Spring y tardan milisegundos. Las propiedades de jqwik pueden ejecutar miles de secuencias.
- ➕ La demo arranca sin Docker en el perfil `memory`, y cambiar a PostgreSQL es cambiar de perfil.
- ➖ Hay que mantener mappers y duplicar algunas estructuras. Es un coste asumido y la suite de contrato lo controla.
