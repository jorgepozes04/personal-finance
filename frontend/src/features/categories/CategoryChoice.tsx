import { Link } from 'react-router'
import { Button } from '@/components/ui/button'
import type { Category } from '../../api/categories'
import { SelectField } from '../../components/SelectField'
import { categoryOptions, type useCategories } from './useCategories'

type Props = {
  categories: ReturnType<typeof useCategories>
  kind: Category['type']
  current?: Category
  value: string
  error?: string
  onChange: (id: string) => void
}

export function CategoryChoice({ categories, kind, current, value, error, onChange }: Props) {
  if (categories.isPending) return <p role="status">Carregando categorias...</p>
  // A failed refresh keeps the list already loaded, so the form stays usable.
  if (!categories.data) {
    return (
      <div className="flex flex-col items-start gap-2">
        <p role="alert">Não foi possível carregar as categorias.</p>
        <Button type="button" variant="outline" onClick={() => void categories.refetch()}>
          Tentar novamente
        </Button>
      </div>
    )
  }
  const options = categoryOptions(categories.data, kind, current)
  if (options.length === 0) {
    return (
      <p>
        Não há categoria de {kind === 'INCOME' ? 'entrada' : 'saída'} ativa.{' '}
        <Link to="/categorias" className="underline underline-offset-4">Cadastrar categoria</Link>
      </p>
    )
  }
  return (
    <SelectField label="Categoria" name="categoryId" value={value} error={error} onChange={(e) => onChange(e.target.value)}>
      <option value="">Escolha uma categoria</option>
      {options.map((category) => (
        <option key={category.id} value={category.id}>
          {category.name}
          {category.archived ? ' (arquivada)' : ''}
        </option>
      ))}
    </SelectField>
  )
}
