I will improve the affiliate product extraction system and fix the visual issues reported.

### 1. Extraction Improvements (`src/server/extract.functions.ts`)
*   **Amazon**:
    *   Add support for `a-price-whole` and `a-price-fraction` to capture prices reliably.
    *   Extract high-resolution images by removing Amazon's sizing tags (e.g., `._AC_UL320_`).
    *   Search for `colorImages` or `imageGalleryData` in the HTML to get all available photos.
*   **Shopee**:
    *   Update the `__NEXT_DATA__` parsing to ensure we get the full list of images and the best available price.
*   **Shein**:
    *   Improve description extraction and find all product images.
*   **Magalu**:
    *   Update selectors for price and images to match their current site structure.
*   **General**:
    *   Increase the limit of extracted images from 10 to 20.
    *   Implement better URL cleanup for all stores to ensure high-quality images.

### 2. Database & Admin Integration
*   Update `src/components/admin/ProductForm.tsx` to handle the new `images` array.
*   Update the save logic to store all extracted images in the database.

### 3. Visual Fixes
*   **`src/components/ProductCard.tsx`**: Change `object-cover` to `object-contain` to prevent unwanted cropping (zoom effect) and ensure full image visibility.
*   **`src/routes/_app/produto.$id.tsx`**: 
    *   Change the main image display to `object-contain`.
    *   Implement a simple image carousel/gallery to display all "imported photos" as requested.

### Technical Details
*   The `images` column was already added to the `products` table via migration.
*   I will use standard CSS for `object-contain` with a light background to maintain a professional look even for non-square images.
