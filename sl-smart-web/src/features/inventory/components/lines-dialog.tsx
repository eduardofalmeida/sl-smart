import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/dialog'

export function LinesDialog({
  open,
  onOpenChange,
  title,
  description,
  lines,
}: {
  open: boolean
  onOpenChange: (open: boolean) => void
  title: string
  description?: string
  lines: Array<{ id: string; title: string; detail: string }>
}) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-lg">
        <DialogHeader>
          <DialogTitle>{title}</DialogTitle>
          {description ? (
            <DialogDescription>{description}</DialogDescription>
          ) : (
            <DialogDescription className="sr-only">{title}</DialogDescription>
          )}
        </DialogHeader>
        <ul className="grid max-h-80 gap-2 overflow-auto">
          {lines.map((line) => (
            <li key={line.id} className="flex items-start justify-between gap-3 rounded-lg border px-3 py-2 text-sm">
              <span>{line.title}</span>
              <span className="text-right text-muted-foreground">{line.detail}</span>
            </li>
          ))}
        </ul>
      </DialogContent>
    </Dialog>
  )
}
