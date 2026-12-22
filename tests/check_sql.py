"""Check the actual SQL strings in the Android sources using a temporary SQLite file."""
from pathlib import Path
import re
import sqlite3
import tempfile

src = Path(__file__).resolve().parents[1] / 'app/src/main/java/ru/college/lavka'
schema = (src / 'ShopDatabase.java').read_text(encoding='utf8')
repo = (src / 'ShopRepository.java').read_text(encoding='utf8')
statements = re.findall(r'db.execSQL\("([^"]+)"', schema)
queries = re.findall(r'db.execSQL\("([^"]+)"', repo)
catalog = ''.join(re.findall(r'"([^"]+)"', repo.split('String sql = ')[1].split(';')[0]))

with tempfile.TemporaryDirectory() as tmp:
    path = Path(tmp) / 'shop.db'
    db = sqlite3.connect(path)
    db.execute('PRAGMA foreign_keys=ON')
    for sql in statements[:7]:
        db.execute(sql)
    for category in ('fruit', 'dairy', 'bread'):
        db.execute(statements[7], (category,))
    for name, category, grams, price in re.findall(r'seed\(db, R.string.(\w+), (\d+), (\d+), (\d+)\)', schema):
        db.execute(statements[8], (name, category, grams, price))
    assert len(db.execute(catalog, (1,)).fetchall()) == 6
    accounts = (src / 'Accounts.java').read_text(encoding='utf8')
    setup, current, login = re.findall(r'"(SELECT [^"]+ FROM Users[^"]*)"', accounts)
    assert not db.execute(setup).fetchone()
    assert not db.execute(current, (1,)).fetchone()
    assert not db.execute(login, ('guest',)).fetchone()
    insert = 'INSERT INTO Users(login,role,salt,password_hash) VALUES(?,?,?,?)'
    for name, role in [('manager', 'admin'), ('alice', 'customer'), ('bob', 'customer')]:
        db.execute(insert, (name, role, b'salt', b'hash'))
    assert db.execute(setup).fetchone()
    assert db.execute(current, (2,)).fetchone()[2] == 'admin'
    assert db.execute(current, (3,)).fetchone()[2] == 'customer'
    assert db.execute(login, ('ALICE',)).fetchone()[0] == 3
    try:
        db.execute(insert, ('Alice', 'customer', b'salt', b'hash'))
    except sqlite3.IntegrityError:
        pass
    else:
        raise AssertionError('Duplicate login accepted')
    print('PASS: setup, roles, guest exclusion and duplicate login')
    def change(product, add):
        with db:
            for sql in (queries[:2] if add else queries[2:4]):
                db.execute(sql, (3, product))
    def total(user=3):
        return sum(row[4]*row[5] for row in db.execute(catalog, (user,)))
    change(3, True)
    change(3, True)
    change(4, True)
    assert total() == 23000 and total(4) == 0
    change(3, False)
    db.close()
    db = sqlite3.connect(path)
    db.execute('PRAGMA foreign_keys=ON')
    assert total() == 14000
    change(3, False)
    change(3, False)
    change(4, False)
    assert total() == 0
    try:
        change(999, True)
    except sqlite3.IntegrityError:
        pass
    else:
        raise AssertionError('Missing foreign key')
    sql = dict(re.findall(r'static final String (\w+) = "([^"]+)";', repo))
    change(3, True)
    change(4, True)
    db.execute('INSERT INTO Cart VALUES(4,1,2)')
    db.commit()
    def checkout(expected):
        with db:
            rows = db.execute(sql['CHECK_CART'], (3,)).fetchall()
            if not rows or rows != expected or any(row[3] != 1 for row in rows):
                return None
            order = db.execute(sql['CREATE_ORDER'], (3,)).lastrowid
            db.execute(sql['COPY_ITEMS'], (order, 3))
            db.execute(sql['CLEAR_CART'], (3,))
            return order
    def history(user):
        return db.execute(sql['HISTORY'], (user,)).fetchall()
    expected = [(3, 1, 9000, 1), (4, 1, 5000, 1)]
    assert checkout(expected[:1]) is None
    db.execute("CREATE TEMP TRIGGER fail_save BEFORE INSERT ON OrderItems BEGIN SELECT RAISE(ABORT,'test'); END")
    try:
        checkout(expected)
    except sqlite3.IntegrityError:
        pass
    assert total() == 14000 and db.execute('SELECT COUNT(*) FROM Orders').fetchone()[0] == 0
    db.execute('DROP TRIGGER fail_save')
    order = checkout(expected)
    assert order and checkout(expected) is None and total() == 0 and total(4) == 23800
    assert not history(4) and not history(1) and history(2) == history(3)
    db.execute('UPDATE Products SET price=20000 WHERE id=3')
    assert sum(row[4]*row[5] for row in history(3)) == 14000
    for role, old, new in [(3,0,0),(2,0,1),(2,0,1),(2,1,2),(2,2,3),(2,3,3)]:
        db.execute(sql['ADVANCE'], (order, old, role))
        assert history(3)[0][9] == new
    db.commit()
    db.close()
    db = sqlite3.connect(path)
    assert len(history(3)) == 2 and history(3)[0][9] == 3
    print('PASS: checkout SQL, rollback, double submit, ownership, historical prices, status sequence')
    db.close()
    print('PASS: 6 products, 230 -> 140 after reopen -> 0, isolation, foreign key')

# Upgrade a populated version 0.4 database using the SQL in ShopDatabase.onUpgrade.
db = sqlite3.connect(':memory:')
db.execute('PRAGMA foreign_keys=ON')
for statement in statements[:5]:
    db.execute(statement)
db.execute('CREATE TABLE OrderItems(order_id INTEGER NOT NULL REFERENCES Orders(id), product_id INTEGER NOT NULL REFERENCES Products(id), quantity INTEGER NOT NULL CHECK(quantity>0), price INTEGER NOT NULL CHECK(price>0), PRIMARY KEY(order_id,product_id))')
db.execute(insert, ('owner', 'admin', b's', b'h'))
db.execute(insert, ('buyer', 'customer', b's', b'h'))
db.execute(statements[7], ('fruit',))
db.execute(statements[8], ('apple', 1, '500 g', 11900))
db.execute('INSERT INTO Cart VALUES(2,1,3)')
db.execute('INSERT INTO Orders(user_id,status) VALUES(2,2)')
db.execute('INSERT INTO OrderItems VALUES(1,1,2,9900)')
db.commit()
with db:
    db.execute('BEGIN')
    for statement in statements[9:]:
        db.execute(statement)
assert statements[5] == statements[10]
def previous_order():
    line = db.execute(sql['HISTORY'], (2,)).fetchone()
    assert line[2:6] == ('apple', '500 g', 9900, 2) and line[9] == 2
previous_order()
assert db.execute(catalog, (2,)).fetchone()[5] == 3
db.execute(statements[7], ('other',))
db.execute(queries[5], ('fruit2', 2))
assert db.execute('SELECT name FROM Categories WHERE id=2').fetchone()[0] == 'fruit2'
db.execute("UPDATE Products SET name='new',pack='1 kg',price=20000,category_id=2,available=0 WHERE id=1")
db.execute(sql['REMOVE_CART_ITEM'], (1,))
assert not db.execute('SELECT * FROM Cart').fetchall()
assert not db.execute(catalog, (2,)).fetchall()
assert db.execute(catalog, (1,)).fetchone()[2] == 'new'
assert db.execute(sql['REMOVE_CATEGORY'], (2,)).rowcount == 0
db.execute('UPDATE Products SET available=1')
assert db.execute(catalog, (2,)).fetchone()[4] == 20000
previous_order()
db.execute(sql['REMOVE_PRODUCT'], (1,))
assert db.execute(sql['REMOVE_CATEGORY'], (2,)).rowcount == 1
assert db.execute('SELECT product_id FROM OrderItems').fetchone()[0] is None
previous_order()
assert not db.execute('PRAGMA foreign_key_check').fetchall()
db.close()
print('PASS: 0.4 migration, category edits, availability, cart cleanup, deletion and preserved orders')
