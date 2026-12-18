import { apiFetch } from './client'
import { sendJson } from './json'
import type { components } from './schema'

export type Category = components['schemas']['CategoryResponse']
export type CreateCategoryInput = components['schemas']['CreateCategoryRequest']
export type UpdateCategoryInput = components['schemas']['UpdateCategoryRequest']

export function fetchCategories(): Promise<Category[]> {
  return apiFetch<Category[]>('/api/categories')
}

export function createCategory(input: CreateCategoryInput): Promise<Category> {
  return sendJson<Category>('POST', '/api/categories', input)
}

export function updateCategory(id: string, input: UpdateCategoryInput): Promise<Category> {
  return sendJson<Category>('PUT', `/api/categories/${id}`, input)
}
