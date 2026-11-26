import {staffLoginAddress} from '../apps/management-web/src/staffUsername.mjs';
try{console.log(await staffLoginAddress(process.argv[2]||''));}
catch(error){console.error(error.message);process.exitCode=1;}
