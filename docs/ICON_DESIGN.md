# 心乐（XINLE）应用图标与装饰素材设计说明

## 1. 设计主题：星夜抱音少女

图标画面是一名二次元白毛 Q 版少女，闭眼微笑、蜷坐侧抱一枚比自己头还大的金色八分音符。白色长发垂到身侧，配蓝紫星形发饰与白蓝裙装；金色音符带暖色星芒，与深蓝紫夜空形成冷暖对比。角色与音符均来自本机生成的原创图像，未下载任何外部素材。

背景是 108 × 108 dp 的全出血向量夜空：

- 深靛蓝 → 紫罗兰 → 玫粉的线性渐变；
- 左上靛蓝、右下玫粉、左下薄荷、右上琥珀四团径向柔光；
- 右上角一弯月牙与 30 余颗圆点 / 四角星芒；
- 上下两条五线谱飘带与 9 个半透明音符，只在主体周围留白处若隐若现。

色彩取自应用主题的夜蓝、长春花蓝、薄荷、琥珀与玫瑰色系，但背景素材不依赖 `Theme.kt` 的 Kotlin 常量，可独立打包。

## 2. 交付文件与职责

| 文件 | 规格 / 作用 |
| --- | --- |
| `app/src/main/res/drawable-nodpi/ic_wole_foreground.png` | 1024 × 1024 RGBA 透明前景。绿幕原始图经抠像、去绿边、抗锯齿边缘还原后，主体包围盒缩放并居中到 1024 画布：可见包围盒 `(184, 210)–(838, 812)`，最大边约 64%，头部、双手、金色音符、身体关键轮廓落在 72 dp 可见区内的 66 dp 安全圈附近，圆形与圆角方形蒙版都不裁掉关键内容。 |
| `app/src/main/res/drawable-nodpi/ic_wole_monochrome.png` | 1024 × 1024 RGBA 单色 Alpha 剪影（纯白 + 前景 Alpha），用于 Android 13+ 主题图标 `<monochrome>`，由系统着色。 |
| `app/src/main/res/drawable/ic_wole_background.xml` | 108 × 108 viewport VectorDrawable：渐变夜空、径向柔光、月牙、星点、五线谱与音符。全程矢量，无外部图片。 |
| `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` | Adaptive Icon：`background=@drawable/ic_wole_background`、`foreground=@drawable/ic_wole_foreground`、`monochrome=@drawable/ic_wole_monochrome`。 |
| `app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml` | 与 `ic_launcher.xml` 相同的圆形备用入口（Manifest 当前 roundIcon 指向 `@mipmap/ic_launcher`，此文件供显式引用）。 |
| `app/src/main/java/com/yinliu/music/ui/theme/WoleDecor.kt` | 独立 Compose 装饰库，详见第 6 节。 |
| `docs/ICON_DESIGN.md` | 本说明。 |

旧的 `drawable/ic_launcher_foreground.xml`、`drawable/ic_launcher_background.xml` 保留原样未动，新 Adaptive Icon 已不再引用它们；确认无其他入口引用后可按需清理。

## 3. 素材来源与生成参数（纯本机）

- 生成环境：本机 ComfyUI-Zluda `http://127.0.0.1:8188`，未调用任何网络生图服务，未下载图库 / 字体 / 贴图。
- 基座模型：`anima-turbo-v1.2.safetensors`
- 文本编码器：`qwen_3_06b_base.safetensors`（`type=stable_diffusion`）
- VAE：`qwen_image_vae.safetensors`
- LoRA：无
- 尺寸：1024 × 1024；`steps=26`；`cfg=1.0`；`sampler=er_sde`；`scheduler=simple`；`denoise=1.0`；**seed=3054**
- 采样器工作流：`UNETLoader → CLIPTextEncode ×2 → EmptyLatentImage → KSampler → VAEDecode → SaveImage`
- 采用输出：本地临时目录 `_wole_art_tmp/wole_icon_l_3054.png`（ComfyUI 输出目录同源文件 `wole_icon_l_3054_00001_.png`）。原始绿幕图为 1024 × 1024，纯色背景中值约 `rgb(76, 114, 79)`。

正向提示词（与请求一致）：

```text
hugging a large glowing golden double eighth note plush toy, holding it with both hands against cheek, note shape like ♫, note is bigger than her head, masterpiece, best quality, score_7, safe, 1girl, solo, chibi, super_deformed, full_body, sitting_on_floor, facing_viewer, curled_up, cute, closed_eyes, gentle_smile, white_hair, long_hair, ahoge, blue_eyes, pale_skin, white_dress, blue_ribbon, lavender_accents, white_thighhighs, star_hair_ornament, dreamy_soft_lighting, sticker_art, clean_lineart, vibrant_pastel_colors, centered_composition, entire_subject_in_frame, isolated_on_flat_solid_bright_green_background, chroma_key_green_background, no_shadow, no_text
```

负向提示词：

```text
worst quality, low quality, score_1, score_2, score_3, blurry, jpeg artifacts, sepia, bad anatomy, bad hands, extra digit, missing fingers, extra limbs, extra arms, extra legs, fused limbs, cropped, out of frame, multiple girls, musical_instrument, guitar, violin, piano, framed_picture, mirror, sheet_music, text, green clothes, green hair, green eyes, gradient background, scenery, busy background, floor, shadow, watermark, signature
```

> 说明：提示词要求“双八分音符抱枕”，该 seed 实际生成了轮廓更干净、体积感更好的**单枚金色八分音符**，仅保留这一张，并以此作为最终视觉。未使用占位音符或旧版矢量图。

### 复现生图请求（本机 Python 片段）

```python
import json, urllib.request

def post(prompt, seed=3054, filename_prefix="wole_icon_l_"):
    wf = {
        "44": {"class_type": "UNETLoader", "inputs": {"unet_name": "anima-turbo-v1.2.safetensors", "weight_dtype": "default"}},
        "45": {"class_type": "CLIPLoader", "inputs": {"clip_name": "qwen_3_06b_base.safetensors", "type": "stable_diffusion", "device": "default"}},
        "15": {"class_type": "VAELoader", "inputs": {"vae_name": "qwen_image_vae.safetensors"}},
        "11": {"class_type": "CLIPTextEncode", "inputs": {"text": POSITIVE, "clip": ["45", 0]}},
        "12": {"class_type": "CLIPTextEncode", "inputs": {"text": NEGATIVE, "clip": ["45", 0]}},
        "28": {"class_type": "EmptyLatentImage", "inputs": {"width": 1024, "height": 1024, "batch_size": 1}},
        "19": {"class_type": "KSampler", "inputs": {"seed": seed, "steps": 26, "cfg": 1.0, "sampler_name": "er_sde", "scheduler": "simple", "denoise": 1.0, "model": ["44", 0], "positive": ["11", 0], "negative": ["12", 0], "latent_image": ["28", 0]}},
        "8": {"class_type": "VAEDecode", "inputs": {"samples": ["19", 0], "vae": ["15", 0]}},
        "1": {"class_type": "SaveImage", "inputs": {"filename_prefix": filename_prefix, "images": ["8", 0]}},
    }
    req = urllib.request.Request("http://127.0.0.1:8188/prompt",
                                 data=json.dumps({"prompt": wf, "client_id": "xinle-icon"}).encode(),
                                 headers={"Content-Type": "application/json"})
    return json.loads(urllib.request.urlopen(req, timeout=60).read())
```

## 4. 透明前景的本地处理流程（可复现）

1. 读取 ComfyUI 原始 PNG；取上 / 下 / 左 / 右边缘条带的中位数作为绿幕背景色 `B ≈ (76, 114, 79)`。
2. 以 `||C − B|| > 70` 作为实心前景种子，对 `5 ≤ ||C − B|| ≤ 70` 的 1–2 px 抗锯齿边环，用最近实心前景色做背景贡献投影，求边缘 Alpha 并反解前景色（去掉绿幕混色）。
3. 反向投影重建 `F = B + (C − B) / α`，再用最近干净前景色混合抑制绿边；删除面积小于 24 px 的离散噪点。
4. 主体包围盒 `(18, 54)–(1024, 980)` 按最大边 65% 等比缩放到 1024 画布（0.64 × 1024），居中到 `(184, 210)`，写入 `drawable-nodpi/ic_wole_foreground.png`；同一 Alpha 生成纯白 `ic_wole_monochrome.png`。
5. 检查：透明区 77.3%，不透明主体 22.1%，没有绿色边缘；在棋盘格、实际 72 dp 视口裁切后的圆形与圆角方形蒙版、432 / 192 / 96 / 48 px 下均实际渲染检查，白毛头部、闭眼表情、双手和金色音符在小尺寸下可辨。

核心抠像与排版函数（Pillow + NumPy + SciPy，本机 Python 3.12 可直接运行）：

```python
from pathlib import Path
import numpy as np
from PIL import Image
from scipy import ndimage as ndi

def smoothstep(x):
    x = np.clip(x, 0.0, 1.0)
    return x * x * (3.0 - 2.0 * x)

def build_foreground(src: Path, dst_fg: Path, dst_mono: Path):
    rgb = np.asarray(Image.open(src).convert("RGB"), dtype=np.float32)
    border = np.concatenate([rgb[:35].reshape(-1, 3), rgb[-20:].reshape(-1, 3),
                             rgb[:, :12].reshape(-1, 3), rgb[:, -12:].reshape(-1, 3)])
    bg = np.median(border, axis=0)
    dist = np.linalg.norm(rgb - bg, axis=2)
    solid = ndi.binary_closing(dist > 70.0, structure=np.ones((2, 2), dtype=bool))
    _, (iy, ix) = ndi.distance_transform_edt(~solid, return_indices=True)
    near_f = rgb[iy, ix]
    vec = near_f - bg
    proj = ((rgb - bg) * vec).sum(axis=2) / np.maximum((vec * vec).sum(axis=2), 1.0)
    alpha = np.where(solid, 1.0, np.clip(proj, 0.0, 1.0))
    alpha[dist < 5.0] = 0.0
    alpha = np.clip((alpha - 0.025) / 0.94, 0.0, 1.0)
    recovered = np.clip(bg + (rgb - bg) / np.maximum(alpha, 0.06)[..., None], 0, 255)
    rim_mix = smoothstep((alpha - 0.08) / 0.55)[..., None]
    fg_rgb = np.where(solid[..., None], rgb, recovered * (1 - rim_mix) + near_f * rim_mix)
    rgba = np.dstack([np.where(alpha[..., None] > 0, fg_rgb, 0), alpha * 255]).astype(np.uint8)
    im = Image.fromarray(rgba, "RGBA")

    # 去离散噪点
    a = np.asarray(im.getchannel("A"), dtype=np.float32)
    labels, n = ndi.label(a > 6)
    if n:
        sizes = ndi.sum(a > 6, labels, index=np.arange(1, n + 1))
        keep = np.zeros(n + 1, dtype=bool); keep[1:] = sizes >= 24
        arr = np.asarray(im).copy(); arr[~keep[labels], 3] = 0
        im = Image.fromarray(arr, "RGBA")

    # 仅对半透明边缘做 0.55 px 平滑
    arr = np.asarray(im).copy()
    a = arr[..., 3].astype(np.float32) / 255.0
    edge = (a > 0.0) & (a < 0.999)
    if edge.any():
        blurred = ndi.gaussian_filter(a, sigma=0.55)
        arr[..., 3] = np.clip(np.round(np.where(edge, 0.55 * a + 0.45 * blurred, a) * 255), 0, 255).astype(np.uint8)
    im = Image.fromarray(arr, "RGBA")

    # 包围盒按最大边 0.64 × 1024 缩放并居中
    ys, xs = np.where(arr[..., 3] > 4)
    bbox = (int(xs.min()), int(ys.min()), int(xs.max()) + 1, int(ys.max()) + 1)
    crop = im.crop(bbox)
    scale = min(1024 * 0.64 / crop.width, 1024 * 0.64 / crop.height)
    crop = crop.resize((round(crop.width * scale), round(crop.height * scale)), Image.Resampling.LANCZOS)
    out = Image.new("RGBA", (1024, 1024), (0, 0, 0, 0))
    out.alpha_composite(crop, ((1024 - crop.width) // 2, (1024 - crop.height) // 2))
    dst_fg.parent.mkdir(parents=True, exist_ok=True)
    out.save(dst_fg, optimize=True)

    mono = np.zeros((1024, 1024, 4), dtype=np.uint8)
    mono[..., :3] = 255
    mono[..., 3] = np.asarray(out.getchannel("A"))
    Image.fromarray(mono, "RGBA").save(dst_mono, optimize=True)
```

## 5. 背景 VectorDrawable 与自适应图标

`drawable/ic_wole_background.xml` 为 108 × 108 dp 全出血背景：线性渐变夜色 + 4 个径向光晕 + 2 组三线谱带 + 9 个半透明八分音符 + 月牙 + 星点。月牙用两段圆弧解析路径绘制，所有形状均为 VectorDrawable 原生路径与 `aapt:attr` 渐变，无位图、无外部依赖。

`mipmap-anydpi-v26/ic_launcher.xml`：

```xml
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_wole_background"/>
    <foreground android:drawable="@drawable/ic_wole_foreground"/>
    <monochrome android:drawable="@drawable/ic_wole_monochrome"/>
</adaptive-icon>
```

`ic_launcher_round.xml` 内容相同。Manifest 现有 `android:icon="@mipmap/ic_launcher"` 与 `android:roundIcon="@mipmap/ic_launcher"` 不需要改动；API 26+ 使用自适应图标，API 33+ 主题图标会使用 `<monochrome>`，更低版本系统忽略该节点。

已实际验证：

- `aapt2 compile --dir app/src/main/res` 和 `aapt2 link`（带临时补全 `package` 的 Manifest，android-35 平台）均退出码 0，资源及 `@drawable/ic_wole_*` 引用可解析。
- `gradle :app:compilePublicDebugKotlin --offline`（本机 `C:\Android\gradle-8.9`）执行成功，包含 `mergePublicDebugResources`、`processPublicDebugResources` 与 Kotlin 编译，`WoleDecor.kt` 无报错。
- 视觉预览：`_wole_art_tmp/wole_icon_preview_final.png`、`wole_icon_circle_512.png`、`wole_icon_squircle_512.png`、`wole_icon_composite_1024.png`（在独立临时目录，不随仓库提交）。预览按自适应图标真实规则裁取 108 dp 画布中央 72 dp 可见区，再套圆形 / 圆角方形蒙版。
- 前景 Alpha 包围盒 `(184, 210)–(838, 812)`，最大边约 64%；1024 画布下主体完整居中，圆形蒙版下主体完好，小尺寸 48 px 仍能辨认白发、闭眼笑脸、双手与金色音符。

## 6. WoleDecor.kt：Compose 装饰库

只依赖 Compose foundation / material3 / ui 和 `androidx.compose.material.icons`（默认使用已引入的 extended 图标 `Icons.Rounded.AutoAwesome`），不引用任何图片、字体或 `Theme.kt` 内部常量。所有颜色都从 `MaterialTheme.colorScheme` 读取或做 `lerp`，浅色 / 深色主题自动适配；无 `clickable` / `pointerInput`，不拦截触摸。

### 6.1 `WoleAtmosphere`

```kotlin
@Composable
fun WoleAtmosphere(
    modifier: Modifier = Modifier,
    starCount: Int = 40,
    noteCount: Int = 6,
    intensity: Float = 1f,
    seed: Int = 20250722,
    content: @Composable BoxScope.() -> Unit = {},
)
```

- 渐变底色（`background` 与 `primary` / `tertiary` 低比例混合）+ 三团径向柔光。
- 两条低透明度五线谱飘带 + 左右留白的音符（原版八分音符路径）。
- 星点 / 四角星芒，种子固定保证布局一致；透明度上限约 0.4，避免干扰正文可读性。
- 两种用法：`Box { WoleAtmosphere(Modifier.matchParentSize()); Content() }`，或 `WoleAtmosphere(Modifier.fillMaxSize()) { Content() }`。

### 6.2 `WoleStarBadge`

```kotlin
@Composable
fun WoleStarBadge(
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    icon: ImageVector = Icons.Rounded.AutoAwesome,
    contentDescription: String? = null,
    tint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    accentColor: Color = MaterialTheme.colorScheme.tertiary,
)
```

- 16 顶点星芒徽章底座（`containerColor` 与 `primary` 的柔和线性渐变）+ 外发光 + 右上 / 左下小星点，中心可放任意 `ImageVector`。
- 想换成音符徽章时直接传 `Icons.Rounded.MusicNote`，无需改库代码。

### 6.3 接入示例

```kotlin
Box(Modifier.fillMaxSize()) {
    WoleAtmosphere(Modifier.matchParentSize(), intensity = 0.9f)
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        WoleStarBadge(contentDescription = "心乐精选")
        Text("今晚，听点喜欢的", style = MaterialTheme.typography.headlineMedium)
    }
}
```
