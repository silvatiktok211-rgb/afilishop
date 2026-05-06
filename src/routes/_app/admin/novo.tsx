import { createFileRoute } from "@tanstack/react-router";
import { ProductForm } from "@/components/admin/ProductForm";

export const Route = createFileRoute("/_app/admin/novo")({
  component: NewProduct,
});

function NewProduct() {
  return (
    <div className="px-4 py-4">
      <h1 className="mb-4 text-2xl font-display font-bold">Novo produto</h1>
      <ProductForm />
    </div>
  );
}
