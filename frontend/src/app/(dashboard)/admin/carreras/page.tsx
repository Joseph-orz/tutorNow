import { CatalogManager } from '@/features/admin/components/CatalogManager';

export default function AdminCarrerasPage() {
  return (
    <section className="flex flex-col gap-4">
      <div>
        <h2 className="text-xl font-bold text-text-main">Carreras</h2>
        <p className="text-sm text-text-muted">
          Crea, renombra, activa o elimina las carreras que los estudiantes eligen en su perfil.
        </p>
      </div>
      <CatalogManager kind="carreras" />
    </section>
  );
}
