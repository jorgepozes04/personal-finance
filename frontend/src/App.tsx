import { Route, Routes } from 'react-router'
import { AuthLayout } from './features/auth/AuthLayout'
import { LoginPage } from './features/auth/LoginPage'
import { RegisterPage } from './features/auth/RegisterPage'
import { RequireAuth } from './features/auth/RequireAuth'
import { ErrorBoundary } from './features/errors/ErrorBoundary'
import { NotFoundPage } from './features/errors/NotFoundPage'
import { CategoriesPage } from './features/categories/CategoriesPage'
import { TransactionFormPage } from './features/transactions/TransactionFormPage'
import { TransactionsPage } from './features/transactions/TransactionsPage'
import { HomePage } from './features/home/HomePage'
import { AppLayout } from './layout/AppLayout'

export default function App() {
  return (
    <ErrorBoundary>
      <Routes>
        <Route element={<AuthLayout />}>
          <Route path="/entrar" element={<LoginPage />} />
          <Route path="/cadastro" element={<RegisterPage />} />
        </Route>
        <Route element={<RequireAuth />}>
          <Route element={<AppLayout />}>
            <Route path="/" element={<HomePage />} />
            <Route path="/lancamentos" element={<TransactionsPage />} />
            <Route path="/lancamentos/novo" element={<TransactionFormPage />} />
            <Route path="/lancamentos/:id" element={<TransactionFormPage />} />
            <Route path="/categorias" element={<CategoriesPage />} />
          </Route>
        </Route>
        <Route path="*" element={<NotFoundPage />} />
      </Routes>
    </ErrorBoundary>
  )
}
