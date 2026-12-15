import * as React from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import type { ColumnDef } from '@tanstack/react-table'
import { MoreHorizontal, Plus, Trash2, Wine } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { toast } from 'sonner'
import { z } from 'zod'
import { FilterBar } from '@/components/data-table/filter-bar'
import { DataTable } from '@/components/data-table/data-table'
import { ConfirmDialog } from '@/components/feedback/confirm-dialog'
import { EmptyState } from '@/components/feedback/empty-state'
import { PageHeader } from '@/components/layout/page-header'
import { Alert } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
  DialogTrigger,
} from '@/components/ui/dialog'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'
import { Form, FormControl, FormDescription, FormField, FormItem, FormLabel, FormMessage } from '@/components/ui/form'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { RadioGroup, RadioGroupItem } from '@/components/ui/radio-group'
import { NativeSelect } from '@/components/ui/native-select'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { SegmentedControl } from '@/components/ui/segmented-control'
import { Sheet, SheetBody, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle, SheetTrigger } from '@/components/ui/sheet'
import { Skeleton } from '@/components/ui/skeleton'
import { Switch } from '@/components/ui/switch'
import { SimpleTooltip } from '@/components/ui/tooltip'
import { maskDecimal } from '@/lib/format'

/*
 * Vitrine do Design System — disponível SOMENTE em desenvolvimento (rota não existe no build de produção).
 * Os registros abaixo são exemplos visuais rotulados como tal e nunca são persistidos.
 */

interface ExampleRow {
  id: string
  name: string
  category: string
  status: 'ativo' | 'inativo'
}

const EXAMPLE_ROWS: ExampleRow[] = Array.from({ length: 23 }, (_, index) => ({
  id: `exemplo-${index + 1}`,
  name: `Item de exemplo ${index + 1}`,
  category: index % 2 === 0 ? 'Bebidas' : 'Porções',
  status: index % 5 === 0 ? 'inativo' : 'ativo',
}))

const columns: ColumnDef<ExampleRow, unknown>[] = [
  { accessorKey: 'name', header: 'Nome' },
  { accessorKey: 'category', header: 'Categoria' },
  {
    accessorKey: 'status',
    header: 'Status',
    cell: ({ row }) => (
      <Badge variant={row.original.status === 'ativo' ? 'success' : 'secondary'}>{row.original.status}</Badge>
    ),
  },
]

const exampleSchema = z.object({
  name: z.string().trim().min(2, 'Informe ao menos 2 caracteres.'),
  price: z
    .string()
    .trim()
    .regex(/^(\d{1,3}(\.\d{3})*|\d+)(,\d{0,2})?$/, 'Use o formato 0,00.'),
})

type ExampleForm = z.infer<typeof exampleSchema>

function Section({ title, description, children }: { title: string; description?: string; children: React.ReactNode }) {
  return (
    <Card>
      <CardHeader>
        <CardTitle>{title}</CardTitle>
        {description && <CardDescription>{description}</CardDescription>}
      </CardHeader>
      <CardContent className="flex flex-wrap items-start gap-3">{children}</CardContent>
    </Card>
  )
}

function ExampleFormSection() {
  const form = useForm<ExampleForm>({ resolver: zodResolver(exampleSchema), defaultValues: { name: '', price: '' } })

  return (
    <Form {...form}>
      <form
        noValidate
        onSubmit={form.handleSubmit((values) => toast.success(`Validação OK: ${values.name}`))}
        className="grid w-full gap-4 sm:max-w-md"
      >
        <FormField
          control={form.control}
          name="name"
          render={({ field }) => (
            <FormItem>
              <FormLabel>Nome</FormLabel>
              <FormControl>
                <Input placeholder="Ex.: Vinho tinto seco" {...field} />
              </FormControl>
              <FormMessage />
            </FormItem>
          )}
        />
        <FormField
          control={form.control}
          name="price"
          render={({ field }) => (
            <FormItem>
              <FormLabel>Preço</FormLabel>
              <div className="relative">
                <span className="pointer-events-none absolute inset-y-0 left-3 z-10 flex items-center text-sm text-muted-foreground" aria-hidden="true">R$</span>
                <FormControl>
                  <Input
                    inputMode="decimal"
                    placeholder="0,00"
                    name={field.name}
                    ref={field.ref}
                    onBlur={field.onBlur}
                    className="pl-10 tabular-nums"
                    value={maskDecimal(String(field.value ?? ''), 2)}
                    onChange={(event) => field.onChange(maskDecimal(event.target.value, 2))}
                  />
                </FormControl>
              </div>
              <FormDescription>Valores monetários são tratados como texto/decimal, nunca float.</FormDescription>
              <FormMessage />
            </FormItem>
          )}
        />
        <Button type="submit" className="justify-self-start">
          Validar
        </Button>
      </form>
    </Form>
  )
}

function ChoiceSection() {
  const [channel, setChannel] = React.useState('mesa')
  const [accepting, setAccepting] = React.useState(true)
  const [printed, setPrinted] = React.useState(false)
  const channels = [
    ['mesa', 'Mesa'],
    ['balcao', 'Balcão'],
    ['delivery', 'Delivery'],
  ] as const

  return (
    <div className="grid w-full gap-6 sm:grid-cols-3">
      <fieldset className="grid gap-2">
        <legend className="text-sm font-medium">Canal</legend>
        <RadioGroup value={channel} onValueChange={setChannel} aria-label="Canal">
          {channels.map(([value, label]) => (
            <div key={value} className="flex items-center gap-2">
              <RadioGroupItem value={value} id={`canal-${value}`} />
              <Label htmlFor={`canal-${value}`} className="font-normal">
                {label}
              </Label>
            </div>
          ))}
        </RadioGroup>
      </fieldset>
      <div className="flex items-center gap-2">
        <Switch id="aceitando" checked={accepting} onCheckedChange={setAccepting} />
        <Label htmlFor="aceitando" className="font-normal">
          Aceitando pedidos
        </Label>
      </div>
      <div className="flex items-center gap-2">
        <Checkbox id="impresso" checked={printed} onCheckedChange={(value) => setPrinted(value === true)} />
        <Label htmlFor="impresso" className="font-normal">
          Imprimir conta
        </Label>
      </div>
    </div>
  )
}

export function DesignSystemPage() {
  const [confirmOpen, setConfirmOpen] = React.useState(false)
  const [search, setSearch] = React.useState('')
  const [page, setPage] = React.useState(0)
  const [pageSize, setPageSize] = React.useState(10)

  const filtered = EXAMPLE_ROWS.filter((row) => row.name.toLowerCase().includes(search.toLowerCase()))
  const pageRows = filtered.slice(page * pageSize, page * pageSize + pageSize)

  return (
    <div className="flex flex-col gap-6">
      <PageHeader
        title="Design System"
        description="Componentes oficiais do SL Smart. Ação em tinta, amarelo só no selo (ambiente de desenvolvimento)."
      />

      <Section title="Botões">
        <Button>Primário</Button>
        <Button variant="secondary">Secundário</Button>
        <Button variant="outline">Contorno</Button>
        <Button variant="ghost">Fantasma</Button>
        <Button variant="destructive">
          <Trash2 /> Excluir
        </Button>
        <Button variant="link">Link</Button>
        <Button loading>Salvando</Button>
        <Button size="touch">
          <Plus /> Toque (PDV)
        </Button>
        <SimpleTooltip content="Dica de ferramenta">
          <Button variant="outline" size="icon" aria-label="Exemplo com tooltip">
            <Wine />
          </Button>
        </SimpleTooltip>
      </Section>

      <Section title="Badges">
        <Badge>Neutro</Badge>
        <Badge variant="primary">Destaque</Badge>
        <Badge variant="secondary">Secundário</Badge>
        <Badge variant="outline">Contorno</Badge>
        <Badge variant="success">Pago</Badge>
        <Badge variant="warning">Pendente</Badge>
        <Badge variant="destructive">Cancelado</Badge>
        <Badge variant="info">Em preparo</Badge>
      </Section>

      <Section title="Escolha" description="Rádio e checkbox valem ao salvar. O interruptor tem efeito imediato. O segmentado padrão tem 40 px, o compacto 32 px e o de toque 44 px.">
        <ChoiceSection />
        <SegmentedControl
          size="sm"
          label="Período compacto"
          value="hoje"
          onValueChange={() => undefined}
          options={[
            { value: 'hoje', label: 'Hoje' },
            { value: 'semana', label: 'Semana' },
          ]}
        />
        <SegmentedControl
          label="Período de toque"
          size="touch"
          value="hoje"
          onValueChange={() => undefined}
          options={[
            { value: 'hoje', label: 'Hoje' },
            { value: 'semana', label: 'Semana' },
          ]}
        />
      </Section>

      <Section title="Formulário" description="React Hook Form + Zod, com mensagens acessíveis. Data de cadastro usa o campo nativo.">
        <ExampleFormSection />
      </Section>

      <Section
        title="Seleção, menus e sobreposições"
        description="Select do Radix para filtro com sentinela. NativeSelect quando o valor vazio entra no formulário. Drawer para cadastro (lg, xl, 2xl ou 3xl). Modal para pergunta curta. ConfirmDialog para ação que espera o servidor."
      >
        <div className="w-56">
          <Select>
            <SelectTrigger aria-label="Forma de pagamento">
              <SelectValue placeholder="Forma de pagamento" />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value="dinheiro">Dinheiro</SelectItem>
              <SelectItem value="pix">PIX</SelectItem>
              <SelectItem value="debito">Débito</SelectItem>
            </SelectContent>
          </Select>
        </div>
        <div className="w-56">
          <NativeSelect aria-label="Categoria nativa" defaultValue="">
            <option value="">Selecione</option>
            <option value="bebidas">Bebidas</option>
            <option value="porcoes">Porções</option>
          </NativeSelect>
        </div>
        <DropdownMenu>
          <DropdownMenuTrigger asChild>
            <Button variant="outline" size="icon" aria-label="Mais ações">
              <MoreHorizontal />
            </Button>
          </DropdownMenuTrigger>
          <DropdownMenuContent>
            <DropdownMenuLabel>Ações</DropdownMenuLabel>
            <DropdownMenuItem>Editar</DropdownMenuItem>
            <DropdownMenuItem>Duplicar</DropdownMenuItem>
            <DropdownMenuSeparator />
            <DropdownMenuItem destructive>Excluir</DropdownMenuItem>
          </DropdownMenuContent>
        </DropdownMenu>
        <Dialog>
          <DialogTrigger asChild>
            <Button variant="outline">Abrir modal</Button>
          </DialogTrigger>
          <DialogContent>
            <DialogHeader>
              <DialogTitle>Modal</DialogTitle>
              <DialogDescription>Conteúdo de exemplo do modal.</DialogDescription>
            </DialogHeader>
            <DialogFooter>
              <Button>Entendi</Button>
            </DialogFooter>
          </DialogContent>
        </Dialog>
        <Sheet>
          <SheetTrigger asChild>
            <Button variant="outline">Abrir drawer</Button>
          </SheetTrigger>
          <SheetContent>
            <SheetHeader>
              <SheetTitle>Drawer</SheetTitle>
              <SheetDescription>Painel lateral para formulários e detalhes.</SheetDescription>
            </SheetHeader>
            <SheetBody>
              <p className="text-sm text-muted-foreground">Conteúdo rolável.</p>
            </SheetBody>
            <SheetFooter>
              <Button>Salvar</Button>
            </SheetFooter>
          </SheetContent>
        </Sheet>
        <Button variant="destructive" onClick={() => setConfirmOpen(true)}>
          Confirmação
        </Button>
        <ConfirmDialog
          open={confirmOpen}
          onOpenChange={setConfirmOpen}
          title="Cancelar item?"
          description="Esta ação será registrada na auditoria."
          confirmLabel="Cancelar item"
          destructive
          onConfirm={() => {
            toast.success('Confirmado')
          }}
        />
        <Button variant="secondary" onClick={() => toast('Notificação de exemplo', { description: 'Sonner' })}>
          Toast
        </Button>
      </Section>

      <Section title="Alertas">
        <div className="grid w-full gap-3 md:grid-cols-2">
          <Alert variant="info" title="Informação">Mensagem informativa.</Alert>
          <Alert variant="success" title="Sucesso">Operação concluída.</Alert>
          <Alert variant="warning" title="Atenção">Estoque abaixo do mínimo.</Alert>
          <Alert variant="destructive" title="Erro">Não foi possível concluir.</Alert>
        </div>
      </Section>

      <Section title="Carregamento e estado vazio">
        <div className="flex w-64 flex-col gap-2">
          <Skeleton className="h-4 w-3/4" />
          <Skeleton className="h-4 w-1/2" />
          <Skeleton className="h-20 w-full" />
        </div>
        <EmptyState title="Nenhum registro" description="Cadastre o primeiro item para começar." className="flex-1" />
      </Section>

      <Card>
        <CardHeader>
          <CardTitle>Tabela com filtros e paginação</CardTitle>
          <CardDescription>Em telas pequenas, a tabela vira lista de cards.</CardDescription>
        </CardHeader>
        <CardContent className="flex flex-col gap-4">
          <FilterBar
            search={search}
            onSearchChange={(value) => {
              setSearch(value)
              setPage(0)
            }}
            onClear={search ? () => setSearch('') : undefined}
          />
          <DataTable
            columns={columns}
            data={pageRows}
            getRowId={(row) => row.id}
            emptyTitle="Nenhum item encontrado"
            renderMobileCard={(row) => (
              <div className="flex items-center justify-between p-4">
                <div>
                  <p className="font-medium">{row.name}</p>
                  <p className="text-xs text-muted-foreground">{row.category}</p>
                </div>
                <Badge variant={row.status === 'ativo' ? 'success' : 'secondary'}>{row.status}</Badge>
              </div>
            )}
            pagination={{
              page,
              pageSize,
              totalElements: filtered.length,
              onPageChange: setPage,
              onPageSizeChange: (size) => {
                setPageSize(size)
                setPage(0)
              },
            }}
          />
        </CardContent>
      </Card>
    </div>
  )
}
