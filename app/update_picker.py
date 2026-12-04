with open("app/src/main/java/com/example/ui/screens/OperatorPortalScreen.kt", "r") as f:
    code = f.read()

import_str = "import androidx.activity.result.PickVisualMediaRequest\n"
if import_str not in code:
    code = import_str + code

if "multiplePhotoPickerLauncher" not in code:
    target_str = "  val coroutineScope = rememberCoroutineScope()"
    replacement = """  val coroutineScope = rememberCoroutineScope()
  val multiplePhotoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickMultipleVisualMedia()
  ) { uris: List<Uri> ->
    if (uris.isNotEmpty() && targetPropertyForPhotos != null) {
      val target = targetPropertyForPhotos!!
      isUploading = true
      uploadProgress = 0.1f
      uploadError = null
      coroutineScope.launch {
        try {
          val uploadedUrls = mutableListOf<String>()
          for ((index, uri) in uris.withIndex()) {
            uploadProgress = 0.1f + ((index + 1).toFloat() / uris.size.toFloat() * 0.8f)
            val result = FirestoreRepository.uploadImageToStorage(target.id, currentOperatorId, uri.toString()) { _ -> }
            if (result.isSuccess) {
              uploadedUrls.add(result.getOrNull() ?: uri.toString())
            } else {
              uploadedUrls.add(uri.toString())
            }
          }
          RoamingRepository.addPropertyPhotos(target.id, uploadedUrls, "OPERATOR", currentOperatorId)
          Toast.makeText(context, "${uploadedUrls.size} images uploaded from Photo Picker!", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
          uploadError = e.message
          Toast.makeText(context, "Upload failed: ${e.message}", Toast.LENGTH_LONG).show()
        } finally {
          isUploading = false
          uploadProgress = 0f
        }
      }
    }
  }"""
    if target_str in code:
        code = code.replace(target_str, replacement, 1)

code = code.replace('galleryLauncher.launch("image/*")', 'multiplePhotoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))')
code = code.replace('Text("From Gallery"', 'Text("Select Multiple"')

with open("app/src/main/java/com/example/ui/screens/OperatorPortalScreen.kt", "w") as f:
    f.write(code)
print("Successfully updated OperatorPortalScreen.kt")
