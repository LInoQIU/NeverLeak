# Run from the EXTRACTED, disposable SOURCE root after dot-sourcing Set-LocalEnv.ps1.
$ErrorActionPreference='Stop'
if(-not ((Test-Path -LiteralPath 'app/build.gradle') -and (Test-Path -LiteralPath 'engine/Cargo.toml'))){throw 'Run from extracted NeverLeak source root'}
$env:CARGO_BUILD_JOBS='1';$env:RUSTFLAGS='-C link-arg=-Wl,-z,max-page-size=16384'
$bin=Join-Path $env:ANDROID_NDK_HOME 'toolchains\llvm\prebuilt\windows-x86_64\bin'
foreach($row in @('aarch64-linux-android|aarch64-linux-android|arm64-v8a','armv7-linux-androideabi|armv7a-linux-androideabi|armeabi-v7a','i686-linux-android|i686-linux-android|x86','x86_64-linux-android|x86_64-linux-android|x86_64')){
 $target,$cc,$abi=$row.Split('|');$linker=Join-Path $bin ($cc+'26-clang.cmd')
 if(-not(Test-Path -LiteralPath $linker)){throw 'Missing NDK r27c compiler'}
 Set-Item -Path ('Env:CARGO_TARGET_'+$target.ToUpperInvariant().Replace('-','_')+'_LINKER') -Value $linker
 & cargo +1.88.0 build --locked --offline --release --manifest-path engine/Cargo.toml --target $target
 if($LASTEXITCODE -ne 0){throw "Rust build failed for $target"}
 $targetDir=if($env:CARGO_TARGET_DIR){$env:CARGO_TARGET_DIR}else{'engine/target'}
 $lib=Join-Path $targetDir ($target+'/release/libtide.so');$dest='app/src/main/jniLibs/'+$abi+'/libtide.so'
 Copy-Item -LiteralPath $lib -Destination $dest
 if((Get-FileHash -LiteralPath $lib).Hash -ne (Get-FileHash -LiteralPath $dest).Hash){throw 'JNI copy mismatch'}
 Write-Output ($abi+' '+(Get-FileHash -LiteralPath $dest).Hash)
}
