import { Route, Routes } from 'react-router'
import { AuthLayout } from './features/auth/AuthLayout'
import { LoginPage } from './features/auth/LoginPage'
import { RegisterPage } from './features/auth/RegisterPage'
import { RequireAuth } from './features/auth/RequireAuth'
import { ErrorBoundary } from './features/errors/ErrorBoundary'
import { NotFoundPage } from './features/errors/NotFoundPage'
import { CardFormPage } from './features/cards/CardFormPage'
import { CardPage } from './features/cards/CardPage'
import { CardsPage } from './features/cards/CardsPage'
import { InvoicePage } from './features/cards/InvoicePage'
import { PurchaseFormPage } from './features/cards/PurchaseFormPage'
import { CategoriesPage } from './features/categories/CategoriesPage'
import { RecurringRuleFormPage } from './features/recurring/RecurringRuleFormPage'
import { RecurringRulesPage } from './features/recurring/RecurringRulesPage'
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
            <Route path="/fixos" element={<RecurringRulesPage />} />
            <Route path="/fixos/novo" element={<RecurringRuleFormPage />} />
            <Route path="/fixos/:id" element={<RecurringRuleFormPage />} />
            <Route path="/cartoes" element={<CardsPage />} />
            <Route path="/cartoes/novo" element={<CardFormPage />} />
            <Route path="/cartoes/:id" element={<CardPage />} />
            <Route path="/cartoes/:id/editar" element={<CardFormPage />} />
            <Route path="/compras/nova" element={<PurchaseFormPage />} />
            <Route path="/compras/:id" element={<PurchaseFormPage />} />
            <Route path="/faturas/:id" element={<InvoicePage />} />
            <Route path="/categorias" element={<CategoriesPage />} />
          </Route>
        </Route>
        <Route path="*" element={<NotFoundPage />} />
      </Routes>
    </ErrorBoundary>
  )
}
