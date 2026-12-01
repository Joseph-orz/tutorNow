import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { CatalogManager } from './CatalogManager';
import {
  createCatalogItem,
  deleteCatalogItem,
  listAdminCatalog,
  updateCatalogItem,
} from '../api/adminApi';

vi.mock('../api/adminApi', () => ({
  listAdminCatalog: vi.fn(),
  createCatalogItem: vi.fn(),
  updateCatalogItem: vi.fn(),
  deleteCatalogItem: vi.fn(),
}));

const listMock = vi.mocked(listAdminCatalog);
const createMock = vi.mocked(createCatalogItem);
const updateMock = vi.mocked(updateCatalogItem);
const deleteMock = vi.mocked(deleteCatalogItem);

const calculo = {
  id: 1,
  nombre: 'Calculo Diferencial',
  activa: true,
  createdAt: '2026-11-01T00:00:00Z',
};

const fisica = {
  id: 2,
  nombre: 'Fisica Mecanica',
  activa: false,
  createdAt: '2026-11-02T00:00:00Z',
};

function pagina(items: typeof calculo[]) {
  return {
    data: items,
    pagination: { page: 0, size: 20, totalElements: items.length, totalPages: 1 },
  };
}

describe('CatalogManager', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    listMock.mockResolvedValue(pagina([calculo, fisica]));
  });

  it('lista el catalogo completo con el estado de cada entrada', async () => {
    render(<CatalogManager kind="materias" />);

    expect(await screen.findByText('Calculo Diferencial')).toBeInTheDocument();
    expect(screen.getByText('Fisica Mecanica')).toBeInTheDocument();
    expect(screen.getByText('Activa')).toBeInTheDocument();
    expect(screen.getByText('Inactiva')).toBeInTheDocument();
    expect(listMock).toHaveBeenCalledWith('materias', { q: undefined, page: 0, size: 20 });
  });

  it('crea una materia nueva y recarga el listado', async () => {
    const user = userEvent.setup();
    createMock.mockResolvedValue({ ...calculo, id: 3, nombre: 'Algebra Lineal' });

    render(<CatalogManager kind="materias" />);
    await screen.findByText('Calculo Diferencial');

    await user.click(screen.getByRole('button', { name: /nueva materia/i }));
    await user.type(screen.getByLabelText('Nombre'), 'Algebra Lineal');
    await user.click(screen.getByRole('button', { name: /^crear$/i }));

    await waitFor(() =>
      expect(createMock).toHaveBeenCalledWith('materias', { nombre: 'Algebra Lineal' }),
    );
    await waitFor(() => expect(listMock).toHaveBeenCalledTimes(2));
  });

  it('edita el nombre y el estado de una entrada', async () => {
    const user = userEvent.setup();
    updateMock.mockResolvedValue({ ...calculo, nombre: 'Calculo Integral', activa: false });

    render(<CatalogManager kind="materias" />);
    await screen.findByText('Calculo Diferencial');

    await user.click(screen.getByRole('button', { name: 'Editar Calculo Diferencial' }));
    const input = screen.getByLabelText('Nombre');
    await user.clear(input);
    await user.type(input, 'Calculo Integral');
    await user.click(screen.getByRole('checkbox', { name: /activa/i }));
    await user.click(screen.getByRole('button', { name: /^guardar$/i }));

    await waitFor(() =>
      expect(updateMock).toHaveBeenCalledWith('materias', 1, {
        nombre: 'Calculo Integral',
        activa: false,
      }),
    );
  });

  it('alterna el estado activa sin abrir el formulario de edicion', async () => {
    const user = userEvent.setup();
    updateMock.mockResolvedValue({ ...fisica, activa: true });

    render(<CatalogManager kind="materias" />);
    await screen.findByText('Fisica Mecanica');

    await user.click(screen.getByRole('button', { name: 'Activar Fisica Mecanica' }));

    await waitFor(() =>
      expect(updateMock).toHaveBeenCalledWith('materias', 2, {
        nombre: 'Fisica Mecanica',
        activa: true,
      }),
    );
  });

  it('pide confirmacion antes de eliminar una entrada', async () => {
    const user = userEvent.setup();
    deleteMock.mockResolvedValue(undefined);

    render(<CatalogManager kind="materias" />);
    await screen.findByText('Calculo Diferencial');

    await user.click(screen.getByRole('button', { name: 'Eliminar Calculo Diferencial' }));
    expect(deleteMock).not.toHaveBeenCalled();

    await user.click(screen.getByRole('button', { name: 'Confirmar eliminar Calculo Diferencial' }));

    await waitFor(() => expect(deleteMock).toHaveBeenCalledWith('materias', 1));
  });

  it('muestra el mensaje del servidor cuando la entrada no se puede eliminar', async () => {
    const user = userEvent.setup();
    deleteMock.mockRejectedValue(
      new Error(
        'No se puede eliminar: la materia tiene tutores o solicitudes asociadas. Desactivala en su lugar.',
      ),
    );

    render(<CatalogManager kind="materias" />);
    await screen.findByText('Calculo Diferencial');

    await user.click(screen.getByRole('button', { name: 'Eliminar Calculo Diferencial' }));
    await user.click(screen.getByRole('button', { name: 'Confirmar eliminar Calculo Diferencial' }));

    expect(
      await screen.findByText(
        'No se puede eliminar: la materia tiene tutores o solicitudes asociadas. Desactivala en su lugar.',
      ),
    ).toBeInTheDocument();
    expect(screen.getByText('Calculo Diferencial')).toBeInTheDocument();
  });

  it('usa el plural correcto y el endpoint de carreras', async () => {
    listMock.mockResolvedValue(pagina([]));

    render(<CatalogManager kind="carreras" />);

    expect(
      await screen.findByText('No hay carreras que coincidan con la búsqueda.'),
    ).toBeInTheDocument();
    expect(listMock).toHaveBeenCalledWith('carreras', { q: undefined, page: 0, size: 20 });
  });
});
