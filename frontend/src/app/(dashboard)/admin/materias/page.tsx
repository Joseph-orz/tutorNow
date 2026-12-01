import { CatalogManager } from '@/features/admin/components/CatalogManager';

export default function AdminMateriasPage() {
  return (
    <section className="flex flex-col gap-4">
      <div>
        <h2 className="text-xl font-bold text-text-main">Materias</h2>
        <p className="text-sm text-text-muted">
          Crea, renombra, activa o elimina las materias que los tutores pueden dictar.
        </p>
      </div>
      <CatalogManager kind="materias" />
    </section>
  );
}
