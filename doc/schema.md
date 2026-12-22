# Схема данных «Лавки»

Внешние ключи включены при открытии SQLite. Стоимость хранится в целых копейках. Сумма вычисляется по количеству и цене каждой позиции.

```mermaid
erDiagram
    Users ||--o{ Cart : owns
    Users ||--o{ Orders : places
    Categories ||--o{ Products : groups
    Products ||--o{ Cart : contains
    Orders ||--|{ OrderItems : includes
    Products o|--o{ OrderItems : references
    Users {
        INTEGER id PK
        TEXT login UK
        TEXT role
        BLOB salt
        BLOB password_hash
    }
    Categories {
        INTEGER id PK
        TEXT name UK
    }
    Products {
        INTEGER id PK
        INTEGER category_id FK
        TEXT name
        TEXT pack
        TEXT description
        TEXT image
        INTEGER price
        INTEGER available
    }
    Cart {
        INTEGER user_id PK,FK
        INTEGER product_id PK,FK
        INTEGER quantity
    }
    Orders {
        INTEGER id PK
        INTEGER user_id FK
        TEXT created_at
        INTEGER status
    }
    OrderItems {
        INTEGER id PK
        INTEGER order_id FK
        INTEGER product_id FK
        TEXT name
        TEXT pack
        INTEGER quantity
        INTEGER price
    }
```

Пара пользователя и товара уникальна в корзине. При оформлении заказа приложение сверяет содержимое корзины, записывает заказ и его позиции, затем очищает корзину в одной транзакции. Для существующего товара пара заказа и товара уникальна. При удалении товара поле product_id в истории становится NULL. Количество и цена положительные. Для поля status допустимы значения от 0 до 3 в порядке от нового заказа до выдачи.
