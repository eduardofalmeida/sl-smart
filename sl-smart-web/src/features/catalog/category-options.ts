import type { Category } from './api/catalog-api'

/** Categorias em árvore, com o pai no rótulo da subcategoria. */
export function categoryFilterOptions(categories: Category[]): Array<{ value: string; label: string }> {
  const byId = new Map(categories.map((category) => [category.id, category]))
  return [...categories]
    .sort((left, right) => {
      const leftRoot = left.parentId ? (byId.get(left.parentId)?.name ?? left.name) : left.name
      const rightRoot = right.parentId ? (byId.get(right.parentId)?.name ?? right.name) : right.name
      const byRoot = leftRoot.localeCompare(rightRoot, 'pt-BR')
      if (byRoot !== 0) return byRoot
      if (!left.parentId && right.parentId) return -1
      if (left.parentId && !right.parentId) return 1
      return left.sortOrder - right.sortOrder || left.name.localeCompare(right.name, 'pt-BR')
    })
    .map((category) => ({
      value: category.id,
      label: category.parentId ? `${byId.get(category.parentId)?.name ?? ''} / ${category.name}` : category.name,
    }))
}
