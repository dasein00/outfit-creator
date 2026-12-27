from pathlib import Path
import hashlib, json, shutil, sys, subprocess, zipfile

# Build-time import only. Never publish raw files, API responses or preview URLs.
# https://movekit.com/docs · https://movekit.com/free-sample · https://movekit.com/license
out, cache = map(Path, sys.argv[1:])
cache.mkdir(parents=True, exist_ok=True)
out.mkdir(parents=True, exist_ok=True)
pins = {
    "106": "fb9659a85c4847e4a098dce060f9910b1986c918c2a96f4cf699db59dc7e5ab2",
    "122": "f0da3e4a0c4db3ed27300729e283747e9cc4241fccfe24137f833bd5e5484c83",
    "131": "1787876010dc7b59c0ca93cb68da9df8c30f7700156641fc19b03f40b24e3866",
    "145": "21a0a0e8372df7215999ca11acd0d6f25c059137ffa51fef1f4d9a36e9f16bd0",
    "174": "be94041a0c12c42da287bb19ce6521558b7161955eeafda1f94a30d387c4d402",
    "186": "1048349b81b00ebfb5d00a8e124ae81c4c0f1b4723a3850859fd1b076b9ccafa",
    "190": "b05e195d89681b2734f6af2c11dfb30543368387f5da82c6f2e4315b61f1838c",
    "197": "9ebe45773bb4dfef5e318c9bc396fe6ce66d6192588a0413fde2319c6044912f",
    "199": "b36de064b6553b5f1abcdda7c4b6ef733072757529200a2fe4d4bf5ce5483cb0",
    "204": "a6424ffa9ea544e963fbc92ae315c4062bbf82dee441540c95ad5d035398c01f",
    "221": "afe0ce0208f9733a661132ad7196ca9b15dfb9c6e11b0ca43a81cd8d915f39dc",
    "75": "8a60d42f2cfc39ab4b7a1215384088d3cc3471fe50f62dfe911e27c2ddedadd6",
    "91": "38eb0b14c86d4b14247188e9ea807ad725f31bc502b65b600e2738b8fe1efe50",
    "97": "4993128fb5b9eece6127e5f08b000fff1f7d151483a219dcc91776be2e586370"
}
def valid(path, digest):
    return path.is_file() and hashlib.sha256(path.read_bytes()).hexdigest() == digest

def fetch(url, body=None):
    cmd = ["curl", "-fsSL", "--retry", "3", "--max-time", "120"]
    if body:
        cmd.extend(["-H", "Content-Type: application/json", "--data-binary", json.dumps(body)])
    result = subprocess.run(cmd + [url], stdout=subprocess.PIPE)
    if result.returncode:
        raise RuntimeError("MoveKit download failed")
    return result.stdout

def install(key, data):
    if hashlib.sha256(data).hexdigest() != pins[key]:
        raise ValueError(f"MoveKit asset changed: {key}")
    (cache / pins[key]).write_bytes(data)

missing = {key for key, digest in pins.items() if not valid(cache / digest, digest)}
sample = {"91": "dumbbell-chest-fly", "197": "pull-ups"}
if missing.intersection(sample):
    import io
    with zipfile.ZipFile(io.BytesIO(fetch("https://movekit.com/downloads/movekit-free-sample.zip"))) as z:
        for key, slug in sample.items():
            install(key, z.read(slug + ".mp4"))

ids = sorted(missing.difference(sample))
if ids:
    batch = {"assetIds": [f"ex{key}-video" for key in ids]}
    deliveries = json.loads(fetch("https://api.movekit.com/v1/deliveries", batch))["data"]
    for row in deliveries:
        key = str(row["exerciseId"])
        if key not in ids or row["sha256"] != pins[key] or row["mediaType"] != "video/mp4":
            raise ValueError("Unexpected MoveKit delivery")
        install(key, fetch(row["url"]))

for key, digest in pins.items():
    if not valid(cache / digest, digest):
        raise ValueError(f"Missing MoveKit video: {key}")
    shutil.copyfile(cache / digest, out / (key + ".mp4"))
print(f"Verified {len(pins)} MoveKit videos")
