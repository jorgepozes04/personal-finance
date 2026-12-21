import type { Category } from '../../api/categories'
import { SelectField } from '../../components/SelectField'

type Props = { value: Category['type']; onChange: (type: Category['type']) => void }

export function TypeChoice({ value, onChange }: Props) {
  return (
    <SelectField label="Tipo" name="kind" value={value} onChange={(e) => onChange(e.target.value as Category['type'])}>
      <option value="EXPENSE">Saída</option>
      <option value="INCOME">Entrada</option>
    </SelectField>
  )
}
