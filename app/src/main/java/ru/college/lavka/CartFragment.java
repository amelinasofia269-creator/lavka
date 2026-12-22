package ru.college.lavka;

public class CartFragment extends ShopSection {
    @Override boolean includes(ShopRepository.Product product, int category) {
        return product.count > 0;
    }
}
