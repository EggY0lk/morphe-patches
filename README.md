<div align="center"> 
<picture>
    <source
      width="512px"
      media="(prefers-color-scheme: dark)"
      srcset="https://raw.githubusercontent.com/MorpheApp/.github/refs/heads/main/profile/assets/morphe-wordmark/morphe_wordmark_dark.svg"
    />
    <img 
      width="512px"
      src="https://raw.githubusercontent.com/MorpheApp/.github/refs/heads/main/profile/assets/morphe-wordmark/morphe_wordmark_light.svg"
     alt="Morphe_logo"/>
</picture>

<a href="https://morphe.software" title="Visit Morphe website"><img src="https://img.shields.io/badge/Website-morphe.software-gray" alt="Website badge"/></a>
</picture>
|<br>
</div> 
&nbsp;
<p align="center">
  <a href="https://morphe.software" title="Download Morphe">
    <img src="https://raw.githubusercontent.com/MorpheApp/.github/refs/heads/main/profile/assets/download-morphe.svg" alt="Download Morphe" width="240"/>
  </a>
  <a href="https://github.com/EggY0lk/morphe-patches-ytm-connect" title="Add to Morphe"><img src=".github/assets/add-to-morphe.svg" alt="Add to Morphe" width="240"/></a>
</p>
&nbsp;

# 🧩 Patches
YouTube Music Connect

## ❓ About
YouTube Music Connect patches enable remote playback control between Pear Desktop and YouTube Music on Android, providing Spotify Connect-like functionality for the open-source YouTube Music ecosystem.

## 🩹 Patches list

<!-- PATCHES_START -->
> **[v0.1.0](https://github.com/EggY0lk/morphe-patches-ytm-connect/releases/tag/v0.1.0)**&nbsp;&nbsp;•&nbsp;&nbsp;`main`&nbsp;&nbsp;•&nbsp;&nbsp;1 patch total
<details>
<summary>📦 YouTube Music&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**🎯 Supported versions:**

|| 🧪&nbsp;9.47.52 | 🧪&nbsp;9.46.55 | 🧪&nbsp;9.44.52 | 9.35.54 | 9.30.53 | 9.15.51 ||
|| :---: | :---: | :---: | :---: | :---: | :---: ||

|| 💊&nbsp;Patch | 📜&nbsp;Description | ⚙️&nbsp;Options ||
||----------|----------------|-----------||
|| [YouTube Music Connect](#youtube-music-connect) | Discover Pear Desktop players on the LAN and remote-control playback, queue and volume. Requires the YouTube Music Connect host plugin on the desktop. |  ||

</details>

&nbsp;

## 🚀 Getting development started

To start using this template, follow these steps:

1. [Setup](https://github.com/MorpheApp/morphe-documentation/blob/main/docs/morphe-development/README.md) your development environment.
2. [Create a new repository using this template](https://github.com/new?template_name=morphe-patches-template&template_owner=MorpheApp). Select create a new repository, and **enable 'Include all branches'**
3. Enable "Allow GitHub Actions to create and approve pull requests" in your repo Settings > Actions > General > Workflow permissions
4. Update the [build.gradle.kts](patches/build.gradle.kts) file (Specifically, the
   [group of the project](patches/build.gradle.kts#L1), and the [About](patches/build.gradle.kts#L6-L11))
5. Update the [README.md](README.md) file to be specific of your repo, and update the links in the [issue templates](.github/ISSUE_TEMPLATE).
6. Choose a name for your patches project. Keep in mind you must use a name that does not
   imply authorship by the Morphe open source project. If unsure, then simply name these
   patches after yourself ("UserXYZ Morphe patches"). See the [NOTICE](NOTICE) for details.
7. (Optional): Add `patches-banner.png` to the project if you want a custom icon to show in
   Morphe Manager instead of your GitHub profile avatar.
8. (Optional): Set `INCLUDE_APP_ICONS = True` in [generate_patches_readme.py](.github/scripts/generate_patches_readme.py) to show app icons in the generated patches list.
