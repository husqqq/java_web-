"""从 Maven 源目录重新生成四个提交包，并检查包内文件内容。"""
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile

root = Path(__file__).resolve().parents[1]
java = root / "src/main/java/edu/course"
layers = {
    "view": [root / "src/main/webapp"],
    "controller": [java / "controller"],
    "service": [java / "service", java / "model"],
    "dao": [java / "dao"],
}

for name, directories in layers.items():
    sources = {}
    for directory in directories:
        entries = {p.relative_to(directory.parent).as_posix(): p for p in sorted(directory.rglob("*"))
                   if p.is_file() and not any(part.startswith(".") for part in p.relative_to(directory).parts)}
        if not entries:
            raise RuntimeError(f"{directory} 缺少源码")
        sources.update(entries)
    archive = root / f"{name}.zip"
    with ZipFile(archive, "w", ZIP_DEFLATED) as bundle:
        for entry, path in sources.items():
            bundle.write(path, entry)
    with ZipFile(archive) as bundle:
        if set(bundle.namelist()) != set(sources) or any(
            bundle.read(entry) != path.read_bytes() for entry, path in sources.items()
        ):
            raise RuntimeError(f"{archive.name} 内容不一致")
    print(f"{archive.name}  {len(sources)} 个文件")
