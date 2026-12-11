# Materiali delle armi di gioco

L’[atlante originale dei materiali](art/napulicraft-weapon-materials.png) nasce dallo strumento integrato ImageGen. È composto da dodici campioni di metallo, legno e materiali per le impugnature.

`java tools/GenWeapons.java` genera i modelli in mano, le relative texture e le icone dell’inventario a partire dai modelli voxel.

## Prompt dei materiali

```text
Use case: stylized-concept. A seamless-looking game texture atlas sheet of opaque materials for fictional Minecraft inventory item models, square with exactly 4 columns and 3 equal rows, no gutters, clear boundaries and material texture continuing to the four edges of each cell, no markings or objects. Top row dark brushed gunmetal grey, forged graphite grey, steel blue edge glints, blackened cylindrical steel. Middle row matte charcoal stippled synthetic grip, near-black ribbed grip rubber, medium reddish walnut straight grain, scratched old timber. Bottom row brushed bright silver steel, moderately oxidized old bronze, worn red painted metal, dark olive textured polymer. Neutral even diffuse lighting, subtle fine scratches, premium tactile materials readable at small scale, true flat straight-on texture swatches, no perspective, letters, graphics, fades, borders, inset or watermarks.
```
