import * as React from 'react'
import { useTranslation } from 'react-i18next'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Label } from '@/components/ui/label'
import { Textarea } from '@/components/ui/textarea'
import { formatMoney } from '@/lib/format'
import type { AddonGroup } from '../api/pos-api'
import { addonGroupCount, invalidAddonGroup } from '../pos-catalog'

/** Limite do servidor para a observação do item. */
export const ITEM_NOTES_MAX = 255

export interface AddonChoice {
  /** Identifica a escolha; uma chave nova reinicia o formulário. */
  key: string
  title: string
  groups: AddonGroup[]
  initialIds: string[]
  initialNotes?: string
  /** Ingredientes da ficha técnica: viram atalhos "Sem X" na observação, sem mudar a baixa (D-126). */
  ingredients?: string[]
  /** Edição de uma linha já lançada. */
  editing?: boolean
}

export interface AddonDialogProps {
  choice: AddonChoice | null
  /** Mostra o campo de observação para a cozinha. */
  withNotes?: boolean
  /** Rótulo do botão de confirmar quando não é edição. */
  confirmLabel: string
  onClose: () => void
  onConfirm: (ids: string[], notes: string) => void
}

/** Escolha de complementos (e, opcionalmente, observação) compartilhada por PDV, comanda e quiosque. */
export function AddonDialog({ choice, withNotes = false, confirmLabel, onClose, onConfirm }: AddonDialogProps) {
  return (
    <Dialog open={Boolean(choice)} onOpenChange={(open) => { if (!open) onClose() }}>
      <DialogContent sheetOnCompact className="max-h-[90dvh] overflow-y-auto sm:max-w-lg">
        {choice ? (
          <AddonForm
            key={`${choice.key}:${choice.initialIds.join(',')}`}
            choice={choice}
            withNotes={withNotes}
            confirmLabel={confirmLabel}
            onClose={onClose}
            onConfirm={onConfirm}
          />
        ) : null}
      </DialogContent>
    </Dialog>
  )
}

function AddonForm({ choice, withNotes, confirmLabel, onClose, onConfirm }: AddonDialogProps & { choice: AddonChoice }) {
  const { t } = useTranslation()
  const notesId = React.useId()
  const [ids, setIds] = React.useState(choice.initialIds)
  const [notes, setNotes] = React.useState(choice.initialNotes ?? '')
  const invalid = invalidAddonGroup(choice.groups, ids)
  const toggle = (group: AddonGroup, optionId: string, checked: boolean) => {
    setIds((current) => {
      if (!checked) return current.filter((id) => id !== optionId)
      const count = addonGroupCount(group, current)
      if (count >= group.maxSelect) return current
      return [...current, optionId]
    })
  }
  return (
    <>
      <DialogHeader>
        <DialogTitle>{choice.title}</DialogTitle>
        <DialogDescription>{choice.groups.length > 0 ? t('pos.addonsHint') : t('pos.notesHint')}</DialogDescription>
      </DialogHeader>
      <div className="grid gap-4">
        {choice.groups.map((group) => (
          <fieldset key={group.id} className="grid gap-2">
            <legend className="text-sm font-medium">{group.name}</legend>
            <p className="text-xs text-muted-foreground">{t('pos.addonRange', { name: group.name, min: group.minSelect, max: group.maxSelect })}</p>
            {group.options.map((option) => (
              <label key={option.id} className="flex min-h-11 items-center gap-3 text-sm">
                <Checkbox
                  checked={ids.includes(option.id)}
                  onCheckedChange={(checked) => toggle(group, option.id, checked === true)}
                />
                <span>{option.name} · {formatMoney(option.price)}</span>
              </label>
            ))}
          </fieldset>
        ))}
        {invalid ? (
          <p className="text-sm text-destructive" role="alert">
            {t('pos.addonRange', { name: invalid.name, min: invalid.minSelect, max: invalid.maxSelect })}
          </p>
        ) : null}
        {withNotes ? (
          <div className="grid gap-1.5">
            <Label htmlFor={notesId}>{t('pos.itemNotes')}</Label>
            <Textarea
              id={notesId}
              value={notes}
              maxLength={ITEM_NOTES_MAX}
              placeholder={t('pos.itemNotesPlaceholder')}
              onChange={(event) => setNotes(event.target.value)}
            />
            {choice.ingredients && choice.ingredients.length > 0 ? (
              <div className="flex flex-wrap gap-2" role="group" aria-label={t('pos.removeIngredients')}>
                {choice.ingredients.map((ingredient) => {
                  const label = t('pos.withoutIngredient', { name: ingredient.toLocaleLowerCase('pt-BR') })
                  const active = notes.split(',').map((part) => part.trim()).includes(label)
                  return (
                    <Button
                      key={ingredient}
                      type="button"
                      size="sm"
                      variant={active ? 'secondary' : 'outline'}
                      aria-pressed={active}
                      onClick={() => setNotes((current) => toggleNote(current, label))}
                    >
                      {label}
                    </Button>
                  )
                })}
              </div>
            ) : null}
          </div>
        ) : null}
      </div>
      <DialogFooter>
        <Button type="button" variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
        <Button type="button" disabled={Boolean(invalid)} onClick={() => onConfirm(ids, notes.trim())}>
          {choice.editing ? t('common.save') : confirmLabel}
        </Button>
      </DialogFooter>
    </>
  )
}

/** Liga/desliga um trecho da observação separado por vírgulas ("Sem cebola, Sem tomate"). */
function toggleNote(current: string, label: string): string {
  const parts = current.split(',').map((part) => part.trim()).filter(Boolean)
  const next = parts.includes(label) ? parts.filter((part) => part !== label) : [...parts, label]
  return next.join(', ').slice(0, ITEM_NOTES_MAX)
}
