package ru.college.lavka;

public abstract class ShopSection extends androidx.fragment.app.Fragment {
    public ShopSection() { super(R.layout.shop_section); }
    abstract boolean includes(ShopRepository.Product product, int category);
}
