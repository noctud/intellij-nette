# Changelog

## [1.4.0] - 2026-12-13

### Added

- Gutter icon on render methods of controls that navigates to the template passed to `render()` or `setFile()`, with the path worked out from `__DIR__`, `dirname()`, constants, properties and variables, or matched by its ending when its start can't be known
- Presenter gutter icon also navigates to the template a view sets with `$this->template->setFile()`

## [1.3.0] - 2026-10-30

### Added

- Gutter icon on presenter actions that navigates to their Latte template
- `$this->template` typed with the template class Nette picks by convention (`ProductTemplate`, `ProductEditTemplate`, `MenuTemplate`)

## [1.2.0] - 2026-03-28

### Added

- Completion, navigation, and highlighting for link/redirect/forward destination strings
- Module hierarchy support in links (e.g. `:Web:Server:Detail:default`)
- Test suite covering all plugin features

### Changed

- Plugin name from Nette Helpers to Nette

## [1.1.1] - 2025-12-14

### Fixed

- Recursion in ControlTypeProvider

## [1.1.0] - 2025-09-02

### Added

- String autocompletion to getComponent(...)
- Presenter class and methods are marked as used

## [1.0.0] - 2025-09-01

### Added

- Component autocompletion
- Component type checking
