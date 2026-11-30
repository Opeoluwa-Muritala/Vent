# Detekt checks

`server-baseline.xml` records the server's 158 pre-existing MagicNumber findings
reported by CI on commit `1ffc8bf` (92 unique Detekt signatures after
deduplicating repeated literals in the same scope). It was generated with standalone Detekt
1.23.8 against `server/src/main/kotlin`, using `config/detekt/detekt.yml`,
the same configuration discovered by the server Gradle task. No rule is
disabled; additional findings still fail CI.

The existing findings include JDBC parameter/column positions, seed fixture
values, and numeric validation limits. Remove individual baseline entries when
replacing those literals with meaningful constants. Do not regenerate the
baseline to accept new findings.
