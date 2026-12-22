package ru.college.lavka;

public class CatalogFragment extends ShopSection {
    @Override boolean includes(ShopRepository.Product product, int category) {
        return category == 0 || category == product.category;
    }
}
