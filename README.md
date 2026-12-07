# InvSee

Plugin na Paper 1.21 z komendą `/invsee <gracz>` – podgląd i pełna edycja ekwipunku gracza online.

## Co można edytować
- ekwipunek i hotbar,
- zbroję (helm, napierśnik, spodnie, buty),
- offhand,
- crafting 2×2 (gdy cel nie ma otwartego innego okna).

Zmiany zapisują się u gracza od razu, a widok odświeża się na żywo. Shift-click działa.

## Uprawnienia
| Permisja | Opis | Domyślnie |
|---|---|---|
| `invsee.use` | podgląd ekwipunku | OP |
| `invsee.edit` | edycja ekwipunku | OP |

Bez `invsee.edit` GUI działa tylko do odczytu.

## Budowanie
Wymagane: Java 21 i Maven.

```bash
mvn package
```

Gotowy plik: `target/InvSee-1.0.0.jar` – wrzuć do `plugins/`.

## Ograniczenia
- Tylko gracze online.
- Brak podglądu Ender Chesta.
