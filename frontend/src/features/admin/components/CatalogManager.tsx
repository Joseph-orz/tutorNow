'use client';

import { useCallback, useEffect, useState } from 'react';
import { Pencil, Plus, RefreshCw, Trash2 } from 'lucide-react';import { Alert } from '@/components/ui/Alert';
import { Button } from '@/components/ui/Button';
import { Input } from '@/components/ui/Input';
import { Spinner } from '@/components/ui/Spinner';
import {
  createCatalogItem,
  deleteCatalogItem,
  listAdminCatalog,
  updateCatalogItem,
  type CatalogKind,
} from '../api/adminApi';
import { PaginationControls } from './PaginationControls';
import { StatusBadge } from './StatusBadge';
import type { AdminCatalogItem, PageResponse } from '../types';

const COPY: Record<CatalogKind, {
  singular: string;
  plural: string;
  searchLabel: string;
  createLabel: string;
  empty: string;
  loadError: string;
  saveError: string;
  deleteError: string;
}> = {
  materias: {
    singular: 'materia',
    plural: 'materias',
    searchLabel: 'Buscar materia por nombre',
    createLabel: 'Nueva materia',
    empty: 'No hay materias que coincidan con la búsqueda.',
    loadError: 'No pudimos cargar las materias. Intenta de nuevo.',
    saveError: 'No pudimos guardar la materia.',
    deleteError: 'No pudimos eliminar la materia.',
  },
  carreras: {
    singular: 'carrera',
    plural: 'carreras',
    searchLabel: 'Buscar carrera por nombre',
    createLabel: 'Nueva carrera',
    empty: 'No hay carreras que coincidan con la búsqueda.',
    loadError: 'No pudimos cargar las carreras. Intenta de nuevo.',
    saveError: 'No pudimos guardar la carrera.',
    deleteError: 'No pudimos eliminar la carrera.',
  },
};

function mensajeDeError(error: unknown, fallback: string): string {
  return error instanceof Error && error.message ? error.message : fallback;
}

export function CatalogManager({ kind }: { kind: CatalogKind }) {
  const copy = COPY[kind];

  const [page, setPage] = useState(0);
  const [q, setQ] = useState('');
  const [pendingQuery, setPendingQuery] = useState('');
  const [result, setResult] = useState<PageResponse<AdminCatalogItem> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [creating, setCreating] = useState(false);
  const [nuevoNombre, setNuevoNombre] = useState('');
  const [editingId, setEditingId] = useState<number | null>(null);
  const [editNombre, setEditNombre] = useState('');
  const [editActiva, setEditActiva] = useState(true);
  const [confirmingDeleteId, setConfirmingDeleteId] = useState<number | null>(null);
  const [busy, setBusy] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setResult(
        await listAdminCatalog(kind, {
          q: pendingQuery || undefined,
          page,
          size: 20,
        }),
      );
    } catch (err) {
      setError(mensajeDeError(err, copy.loadError));
    } finally {
      setLoading(false);
    }
  }, [kind, pendingQuery, page, copy.loadError]);

  useEffect(() => {
    void load();
  }, [load]);

  function submitSearch(e: React.FormEvent) {
    e.preventDefault();
    setPage(0);
    setPendingQuery(q.trim());
  }

  async function handleCreate(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    setBusy(true);
    try {
      await createCatalogItem(kind, { nombre: nuevoNombre.trim() });
      setCreating(false);
      setNuevoNombre('');
      await load();
    } catch (err) {
      setError(mensajeDeError(err, copy.saveError));
    } finally {
      setBusy(false);
    }
  }

  function startEdit(item: AdminCatalogItem) {
    setError(null);
    setConfirmingDeleteId(null);
    setEditingId(item.id);
    setEditNombre(item.nombre);
    setEditActiva(item.activa);
  }

  async function handleUpdate(e: React.FormEvent) {
    e.preventDefault();
    if (editingId === null) return;
    setError(null);
    setBusy(true);
    try {
      await updateCatalogItem(kind, editingId, {
        nombre: editNombre.trim(),
        activa: editActiva,
      });
      setEditingId(null);
      await load();
    } catch (err) {
      setError(mensajeDeError(err, copy.saveError));
    } finally {
      setBusy(false);
    }
  }

  async function handleToggle(item: AdminCatalogItem) {
    setError(null);
    setBusy(true);
    try {
      await updateCatalogItem(kind, item.id, { nombre: item.nombre, activa: !item.activa });
      await load();
    } catch (err) {
      setError(mensajeDeError(err, copy.saveError));
    } finally {
      setBusy(false);
    }
  }

  async function handleDelete(id: number) {
    setError(null);
    setBusy(true);
    try {
      await deleteCatalogItem(kind, id);
      setConfirmingDeleteId(null);
      await load();
    } catch (err) {
      setError(mensajeDeError(err, copy.deleteError));
    } finally {
      setBusy(false);
    }
  }

  return (
    <section aria-label={`Gestion de ${copy.plural}`} className="flex flex-col gap-4">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-end">
        <form onSubmit={submitSearch} className="flex flex-1 flex-col gap-3 sm:flex-row sm:items-end">
          <Input
            id={`admin-${kind}-q`}
            label="Buscar"
            type="search"
            placeholder={copy.searchLabel}
            value={q}
            onChange={(e) => setQ(e.target.value)}
          />
          <Button type="submit" variant="ghost" className="w-auto shrink-0">
            <RefreshCw className="mr-2 h-4 w-4" aria-hidden="true" />
            Buscar
          </Button>
        </form>
        <Button
          type="button"
          className="w-auto shrink-0"
          onClick={() => {
            setError(null);
            setCreating((current) => !current);
            setEditingId(null);
          }}
        >
          <Plus className="mr-2 h-4 w-4" aria-hidden="true" />
          {copy.createLabel}
        </Button>
      </div>

      {error ? <Alert type="error">{error}</Alert> : null}

      {creating ? (
        <form
          onSubmit={handleCreate}
          className="flex flex-col gap-3 rounded-2xl border border-brand-poli bg-bg-surface p-4 sm:flex-row sm:items-end"
        >
          <Input
            id={`admin-${kind}-nueva`}
            label="Nombre"
            value={nuevoNombre}
            maxLength={120}
            required
            onChange={(e) => setNuevoNombre(e.target.value)}
          />
          <div className="flex gap-2">
            <Button type="submit" className="w-auto" disabled={busy || nuevoNombre.trim() === ''}>
              Crear
            </Button>
            <Button
              type="button"
              variant="ghost"
              className="w-auto"
              onClick={() => {
                setCreating(false);
                setNuevoNombre('');
              }}
            >
              Cancelar
            </Button>
          </div>
        </form>
      ) : null}

      {loading ? (
        <div className="flex justify-center py-16">
          <Spinner />
        </div>
      ) : result && result.data.length > 0 ? (
        <div className="flex flex-col gap-3">
          {result.data.map((item) =>
            editingId === item.id ? (
              <form
                key={item.id}
                onSubmit={handleUpdate}
                aria-label={`Editar ${item.nombre}`}
                className="flex flex-col gap-3 rounded-2xl border border-brand-poli bg-bg-surface p-4 sm:flex-row sm:items-end"
              >
                <Input
                  id={`admin-${kind}-editar-${item.id}`}
                  label="Nombre"
                  value={editNombre}
                  maxLength={120}
                  required
                  onChange={(e) => setEditNombre(e.target.value)}
                />
                <label className="flex min-h-[44px] items-center gap-2 text-sm text-text-main">
                  <input
                    type="checkbox"
                    checked={editActiva}
                    onChange={(e) => setEditActiva(e.target.checked)}
                  />
                  Activa
                </label>
                <div className="flex gap-2">
                  <Button type="submit" className="w-auto" disabled={busy || editNombre.trim() === ''}>
                    Guardar
                  </Button>
                  <Button
                    type="button"
                    variant="ghost"
                    className="w-auto"
                    onClick={() => setEditingId(null)}
                  >
                    Cancelar
                  </Button>
                </div>
              </form>
            ) : (
              <article
                key={item.id}
                className="flex flex-col gap-3 rounded-2xl border border-border-color bg-bg-surface p-4 shadow-sm transition-colors duration-200 hover:border-brand-poli sm:flex-row sm:items-center sm:justify-between"
              >
                <div className="flex min-w-0 flex-wrap items-center gap-2">
                  <h3 className="truncate text-base font-semibold text-text-main">{item.nombre}</h3>
                  <StatusBadge
                    label={item.activa ? 'Activa' : 'Inactiva'}
                    tone={item.activa ? 'success' : 'warning'}
                  />
                </div>
                <div className="flex flex-wrap gap-2">
                  <ActionChip
                    text="Editar"
                    ariaLabel={`Editar ${item.nombre}`}
                    icon={<Pencil className="h-3.5 w-3.5" aria-hidden="true" />}
                    disabled={busy}
                    onClick={() => startEdit(item)}
                  />
                  <ActionChip
                    text={item.activa ? 'Desactivar' : 'Activar'}
                    ariaLabel={item.activa ? `Desactivar ${item.nombre}` : `Activar ${item.nombre}`}
                    icon={<RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />}
                    disabled={busy}
                    onClick={() => void handleToggle(item)}
                  />
                  {confirmingDeleteId === item.id ? (
                    <>
                      <ActionChip
                        text="Si, eliminar"
                        ariaLabel={`Confirmar eliminar ${item.nombre}`}
                        icon={<Trash2 className="h-3.5 w-3.5" aria-hidden="true" />}
                        disabled={busy}
                        tone="danger"
                        onClick={() => void handleDelete(item.id)}
                      />
                      <ActionChip
                        text="Cancelar"
                        ariaLabel={`Cancelar eliminar ${item.nombre}`}
                        icon={<RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />}
                        disabled={busy}
                        onClick={() => setConfirmingDeleteId(null)}
                      />
                    </>
                  ) : (
                    <ActionChip
                      text="Eliminar"
                      ariaLabel={`Eliminar ${item.nombre}`}
                      icon={<Trash2 className="h-3.5 w-3.5" aria-hidden="true" />}
                      disabled={busy}
                      tone="danger"
                      onClick={() => {
                        setError(null);
                        setEditingId(null);
                        setConfirmingDeleteId(item.id);
                      }}
                    />
                  )}
                </div>
              </article>
            ),
          )}
          <PaginationControls pagination={result.pagination} onChangePage={setPage} />
        </div>
      ) : (
        <Alert type="info">{copy.empty}</Alert>
      )}
    </section>
  );
}

interface ActionChipProps {
  text: string;
  ariaLabel: string;
  icon: React.ReactNode;
  disabled: boolean;
  tone?: 'default' | 'danger';
  onClick: () => void;
}

function ActionChip({ text, ariaLabel, icon, disabled, tone = 'default', onClick }: ActionChipProps) {
  return (
    <button
      type="button"
      aria-label={ariaLabel}
      title={ariaLabel}
      onClick={onClick}
      disabled={disabled}
      className={`inline-flex min-h-[44px] items-center gap-1.5 rounded-lg px-3 py-2 text-xs font-semibold transition-colors duration-200 focus:outline-none focus:ring-2 focus:ring-brand-poli disabled:cursor-not-allowed disabled:opacity-50 ${
        tone === 'danger'
          ? 'border border-error text-error hover:bg-error/10'
          : 'border border-border-color text-text-muted hover:border-brand-poli hover:text-brand-poli'
      }`}
    >
      {icon}
      {text}
    </button>
  );
}
