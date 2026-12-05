import os

import psycopg
from psycopg.rows import dict_row

DB_HOST = os.environ.get("DB_HOST", "localhost")
DB_PORT = os.environ.get("DB_PORT", "5432")
DB_USER = os.environ.get("DB_USER", "postgres")
DB_PASSWORD = os.environ.get("DB_PASSWORD", "")
DB_NAME = os.environ.get("DB_NAME", "postgres")

DATABASE_URL = f"postgresql://{DB_USER}:{DB_PASSWORD}@{DB_HOST}:{DB_PORT}/{DB_NAME}"

# 由 Java SchemaInitializer 启动时创建；Python 靠索引名区分「内容重复」与其他唯一冲突
CONTENT_HASH_INDEX = "ux_reference_image_content_hash"


def connect():
    """返回一个 autocommit 的连接，row 用 dict 方便按列名取值。"""
    return psycopg.connect(DATABASE_URL, row_factory=dict_row, autocommit=True)


def query_one(sql, params=None):
    """通用单行查询，返回第一个 dict_row 或 None"""
    with connect() as conn, conn.cursor() as cur:
        cur.execute(sql, params)
        return cur.fetchone()


def _insert_image(sql: str, params: tuple) -> int | None:
    """执行插入并返回自增 id；撞 content_hash 唯一索引时返回 None，表示内容已被并发入库。"""
    with connect() as conn, conn.cursor() as cur:
        try:
            cur.execute(sql, params)
            return cur.fetchone()["id"]
        except psycopg.errors.UniqueViolation as e:
            # 只认内容哈希索引：其他唯一约束（如 faiss_id）冲突仍属异常，必须抛出
            if e.diag.constraint_name != CONTENT_HASH_INDEX:
                raise
            return None


def insert_image(file_name: str, file_path: str, content_hash: str | None = None) -> int | None:
    """插入一条图片元数据，返回自增主键 id；内容哈希重复时返回 None。

    file_path 为相对 STORAGE_DIR 的路径。
    """
    sql = (
        "INSERT INTO reference_image (file_name, file_path, content_hash) "
        "VALUES (%s, %s, %s) RETURNING id"
    )
    return _insert_image(sql, (file_name, file_path, content_hash))


def list_all_ordered():
    """按主键升序返回全部记录，用于建索引时确定 FAISS 行号顺序。"""
    sql = "SELECT id, file_name, file_path FROM reference_image ORDER BY id"
    with connect() as conn, conn.cursor() as cur:
        cur.execute(sql)
        return cur.fetchall()


def bind_faiss_ids(pairs):
    """批量回填 faiss_id（行号）。pairs = [(faiss_row, db_id), ...]"""
    sql = "UPDATE reference_image SET faiss_id = %s WHERE id = %s"
    with connect() as conn, conn.cursor() as cur:
        cur.executemany(sql, pairs)


def get_by_faiss_id(faiss_id: int):
    """Spring Boot 或 Python 反查用：FAISS 行号 -> 图片元数据。"""
    sql = (
        "SELECT id, file_name, file_path "
        "FROM reference_image WHERE faiss_id = %s"
    )
    with connect() as conn, conn.cursor() as cur:
        cur.execute(sql, (faiss_id,))
        return cur.fetchone()


def unbind_faiss_ids(ids: list[int]) -> int:
    """将指定 id 列表的 faiss_id 置为 NULL，返回影响行数。"""
    if not ids:
        return 0
    sql = "UPDATE reference_image SET faiss_id = NULL WHERE id = ANY(%s)"
    with connect() as conn, conn.cursor() as cur:
        cur.execute(sql, (ids,))
        return cur.rowcount


def list_faiss_bindings():
    """返回所有已绑定 FAISS 行号的记录，按行号升序。"""
    sql = (
        "SELECT id, faiss_id, file_name, file_path FROM reference_image "
        "WHERE faiss_id IS NOT NULL ORDER BY faiss_id"
    )
    with connect() as conn, conn.cursor() as cur:
        cur.execute(sql)
        return cur.fetchall()


def replace_faiss_ids(pairs):
    """整体替换 faiss_id 绑定。pairs = [(faiss_row, db_id), ...]

    FAISS 行号有唯一约束，先全部置 NULL 再写入，避免行号压缩时中途撞上旧值。
    """
    with connect() as conn, conn.cursor() as cur:
        with conn.transaction():
            cur.execute("UPDATE reference_image SET faiss_id = NULL WHERE faiss_id IS NOT NULL")
            if pairs:
                cur.executemany(
                    "UPDATE reference_image SET faiss_id = %s WHERE id = %s", pairs
                )


def get_images_by_ids(ids: list[int]):
    """按主键批量查询图片，用于删除前取文件路径与 faiss_id。"""
    if not ids:
        return []
    sql = "SELECT id, faiss_id, file_name, file_path FROM reference_image WHERE id = ANY(%s)"
    with connect() as conn, conn.cursor() as cur:
        cur.execute(sql, (ids,))
        return cur.fetchall()


def delete_images(ids: list[int]) -> int:
    """删除图片记录及其灵感板关联，返回删除的图片行数。"""
    if not ids:
        return 0
    with connect() as conn, conn.cursor() as cur:
        with conn.transaction():
            # board_images / reference_session_image 对 reference_image 有外键约束，必须先删关联
            cur.execute("DELETE FROM board_images WHERE image_id = ANY(%s)", (ids,))
            cur.execute("DELETE FROM reference_session_image WHERE image_id = ANY(%s)", (ids,))
            cur.execute("DELETE FROM reference_image WHERE id = ANY(%s)", (ids,))
            return cur.rowcount


def referenced_file_paths(paths: list[str]) -> set[str]:
    """返回仍然被其他记录引用的文件路径，删除物理文件前用于防止误删共享文件。"""
    if not paths:
        return set()
    sql = "SELECT DISTINCT file_path FROM reference_image WHERE file_path = ANY(%s)"
    with connect() as conn, conn.cursor() as cur:
        cur.execute(sql, (paths,))
        return {row["file_path"] for row in cur.fetchall()}


def insert_image_with_source(
    file_name: str,
    file_path: str,
    source: str = "local",
    source_id: str | None = None,
    source_url: str | None = None,
    photographer: str | None = None,
    content_hash: str | None = None,
) -> int | None:
    """插入一条带来源信息的图片记录，返回自增主键 id；内容哈希重复时返回 None。

    file_path 为相对 STORAGE_DIR 的路径。
    """
    sql = (
        "INSERT INTO reference_image "
        "(file_name, file_path, source, source_id, source_url, photographer, content_hash) "
        "VALUES (%s, %s, %s, %s, %s, %s, %s) RETURNING id"
    )
    return _insert_image(
        sql,
        (file_name, file_path, source, source_id, source_url, photographer, content_hash),
    )


def exists_by_hash(content_hash: str) -> int | None:
    """按内容哈希查找图片 id，用于上传/导入去重。"""
    row = query_one(
        "SELECT id FROM reference_image WHERE content_hash = %s LIMIT 1",
        (content_hash,),
    )
    return row["id"] if row else None


def exists_by_source_id(source_id: str) -> bool:
    """检查 source_id 是否已存在（用于 Pexels 去重）。"""
    sql = "SELECT 1 FROM reference_image WHERE source_id = %s LIMIT 1"
    with connect() as conn, conn.cursor() as cur:
        cur.execute(sql, (source_id,))
        return cur.fetchone() is not None


def get_max_faiss_id() -> int | None:
    """返回当前最大的 faiss_id，用于增量追加时确定新行号起点。"""
    sql = "SELECT MAX(faiss_id) AS max_id FROM reference_image"
    with connect() as conn, conn.cursor() as cur:
        cur.execute(sql)
        row = cur.fetchone()
        return row["max_id"] if row else None


# ---------- Board 相关 ----------

def list_boards() -> list[dict]:
    """查询所有灵感板，按创建时间倒序。"""
    sql = "SELECT id, name, description, created_at FROM boards ORDER BY created_at DESC"
    with connect() as conn, conn.cursor() as cur:
        cur.execute(sql)
        return cur.fetchall()


def get_board_with_images(board_id: int) -> dict | None:
    """查询单个灵感板及其关联图片，图片按加入时间倒序（同批用 image_id 倒序兜底）。"""
    sql = "SELECT id, name, description, created_at FROM boards WHERE id = %s"
    with connect() as conn, conn.cursor() as cur:
        cur.execute(sql, (board_id,))
        board = cur.fetchone()
        if not board:
            return None

        cur.execute(
            "SELECT ri.id, ri.faiss_id, ri.file_name, ri.file_path, "
            "ri.source, ri.source_id, ri.source_url, ri.photographer "
            "FROM reference_image ri "
            "JOIN board_images bi ON bi.image_id = ri.id "
            "WHERE bi.board_id = %s "
            "ORDER BY bi.added_at DESC, bi.image_id DESC",
            (board_id,),
        )
        board["images"] = cur.fetchall()
        return board
